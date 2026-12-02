-- =============================================================================
--  校园实验室预约与设备管理系统 —— 统计与特色分析查询
--  依赖：01-schema.sql、02-constraints.sql、03-seed.sql
--  版本：v1.0    作者：李鹏（2024141460031）    日期：2026-12-01
--
--  本文件是"指标口径"的唯一权威来源：
--  后端 Mapper 中的统计 SQL 一律以此为准，前端展示的数值必须可被这些语句复现。
--  每条查询上方标注对应的指标编号（M-x）与需求编号（FR-x），便于测试用例追溯。
-- =============================================================================

USE lab_reservation;

-- =============================================================================
--  一、统计功能（课程要求：至少 1 项业务数据统计）
-- =============================================================================

-- M-1 全局指标卡：预约总次数、累计使用时长、预约通过率
--    口径说明：
--      预约总次数 = 排除"已取消""已拒绝"的有效预约单数
--      使用时长   = 状态为 APPROVED/FINISHED 的时段数 × 2 小时
--      通过率     = 审批通过数 ÷ 已审批总数（分母不含 PENDING 与 CANCELLED，
--                   否则"尚未审批"会被误算为"未通过"，导致指标随待办积压而虚低）
SELECT COALESCE(SUM(reservation_cnt), 0)                               AS reservation_total,
       COALESCE(SUM(used_hours), 0)                                    AS total_hours,
       COALESCE(SUM(approved_cnt), 0)                                 AS approved_cnt,
       COALESCE(SUM(decided_cnt), 0)                                   AS decided_cnt,
       ROUND(SUM(approved_cnt) * 100.0 / NULLIF(SUM(decided_cnt), 0), 2) AS pass_rate
FROM v_lab_usage;

-- M-2 设备完好率（全局）
--    口径：完好率 = 状态为 NORMAL 的设备数 ÷ 未报废设备数
--    说明：分母剔除 SCRAPPED。已报废设备谈不上"完好与否"，计入分母会让指标
--          随设备自然退役持续走低，失去运维参考意义。
SELECT SUM(status = 'NORMAL')                                              AS normal_cnt,
       SUM(status IN ('NORMAL', 'MAINTENANCE'))                            AS active_cnt,
       SUM(status = 'SCRAPPED')                                            AS scrapped_cnt,
       COUNT(*)                                                            AS total_cnt,
       ROUND(SUM(status = 'NORMAL') * 100.0
             / NULLIF(SUM(status IN ('NORMAL', 'MAINTENANCE')), 0), 2)     AS intact_rate
FROM device;

-- M-3 实验室使用排行（按预约次数与使用时长双维度排序）
SELECT lab_code, lab_name, building, reservation_cnt, used_hours,
       approved_cnt, decided_cnt,
       ROUND(approved_cnt * 100.0 / NULLIF(decided_cnt, 0), 2) AS pass_rate
FROM v_lab_usage
ORDER BY reservation_cnt DESC, used_hours DESC;

-- M-4 预约状态分布（用于前端环形图与"待办提醒"）
SELECT status,
       COUNT(*)                                                  AS cnt,
       ROUND(COUNT(*) * 100.0 / (SELECT COUNT(*) FROM reservation), 2) AS pct
FROM reservation
GROUP BY status
ORDER BY FIELD(status, 'PENDING', 'APPROVED', 'FINISHED', 'REJECTED', 'CANCELLED');

-- =============================================================================
--  二、特色分析一：预约热力图（FR-11）
--  以"星期 × 时段"为二维坐标，统计预约密度，用于识别高峰时段并指导排课/值班。
--  支持三种筛选：实验室、时间范围、实验室类型。
-- =============================================================================

-- A-1 全量热力图（7 行 × 6 列）
SELECT weekday,
       SUM(CASE WHEN slot = 1 THEN booking_cnt ELSE 0 END) AS `08-10`,
       SUM(CASE WHEN slot = 2 THEN booking_cnt ELSE 0 END) AS `10-12`,
       SUM(CASE WHEN slot = 3 THEN booking_cnt ELSE 0 END) AS `13-15`,
       SUM(CASE WHEN slot = 4 THEN booking_cnt ELSE 0 END) AS `15-17`,
       SUM(CASE WHEN slot = 5 THEN booking_cnt ELSE 0 END) AS `17-19`,
       SUM(CASE WHEN slot = 6 THEN booking_cnt ELSE 0 END) AS `19-21`,
       SUM(booking_cnt)                                    AS day_total
FROM v_reservation_heatmap
GROUP BY weekday
ORDER BY weekday;

-- A-2 带筛选条件的热力图（实验室 + 最近 30 天）
--    实际后端把 :labId / :startDate / :endDate 作为可选参数拼入 WHERE。
SELECT WEEKDAY(r.reserve_date) + 1 AS weekday,
       s.slot,
       COUNT(*)                   AS booking_cnt
FROM reservation r
JOIN (WITH RECURSIVE seq (slot) AS (SELECT 1 UNION ALL SELECT slot + 1 FROM seq WHERE slot < 6)
      SELECT slot FROM seq) s
  ON s.slot BETWEEN r.start_slot AND r.end_slot
WHERE r.status IN ('PENDING', 'APPROVED', 'FINISHED')
  AND r.lab_id = 2
  AND r.reserve_date BETWEEN DATE_SUB(CURDATE(), INTERVAL 30 DAY) AND CURDATE()
GROUP BY WEEKDAY(r.reserve_date) + 1, s.slot
ORDER BY weekday, s.slot;

-- A-3 高峰时段 TOP 5（热力图的结论提炼，直接给管理者看的结论）
SELECT CONCAT('星期', ELT(weekday, '一', '二', '三', '四', '五', '六', '日'),
              ' 第', slot, ' 时段') AS peak_slot,
       booking_cnt,
       ROUND(booking_cnt * 100.0 / (SELECT SUM(booking_cnt) FROM v_reservation_heatmap), 2) AS share_pct
FROM (SELECT weekday, slot, SUM(booking_cnt) AS booking_cnt
        FROM v_reservation_heatmap
       GROUP BY weekday, slot) t
ORDER BY booking_cnt DESC
LIMIT 5;

-- =============================================================================
--  三、特色分析二：设备故障排行与月度趋势（FR-12）
--  用于识别高频故障设备（优先更换而非反复维修）与故障的时间规律（安排预防性维护）。
-- =============================================================================

-- A-4 故障排行 TOP 10：按报修次数、累计维修成本、平均修复时长排序
--    平均修复时长 = AVG(结单时间 - 报修时间)，仅统计已结单记录
SELECT d.device_code, d.device_name, c.category_name, l.lab_name,
       COUNT(m.maintenance_id)                                        AS fault_cnt,
       ROUND(SUM(m.cost), 2)                                          AS total_cost,
       ROUND(AVG(CASE WHEN m.finish_time IS NOT NULL
                      THEN TIMESTAMPDIFF(HOUR, m.report_time, m.finish_time) END), 1) AS avg_fix_hours
FROM maintenance m
JOIN device d          ON d.device_id = m.device_id
JOIN device_category c ON c.category_id = d.category_id
JOIN lab l             ON l.lab_id = d.lab_id
GROUP BY d.device_id, d.device_code, d.device_name, c.category_name, l.lab_name
ORDER BY fault_cnt DESC, total_cost DESC
LIMIT 10;

-- A-5 月度故障趋势（近 6 个月）：故障数、维修成本、平均修复时长
SELECT DATE_FORMAT(m.report_time, '%Y-%m')                              AS ym,
       COUNT(*)                                                         AS fault_cnt,
       ROUND(SUM(m.cost), 2)                                            AS total_cost,
       ROUND(AVG(CASE WHEN m.finish_time IS NOT NULL
                      THEN TIMESTAMPDIFF(HOUR, m.report_time, m.finish_time) END), 1) AS avg_fix_hours
FROM maintenance m
WHERE m.report_time >= DATE_SUB(CURDATE(), INTERVAL 6 MONTH)
GROUP BY DATE_FORMAT(m.report_time, '%Y-%m')
ORDER BY ym;

-- A-6 按故障类型分布（补充维度：定位"哪类问题最常发生"）
SELECT fault_type,
       COUNT(*)                                                  AS fault_cnt,
       ROUND(COUNT(*) * 100.0 / (SELECT COUNT(*) FROM maintenance), 2) AS pct,
       ROUND(SUM(cost), 2)                                       AS total_cost
FROM maintenance
GROUP BY fault_type
ORDER BY fault_cnt DESC;

-- =============================================================================
--  四、辅助查询（管理端列表与审计）
-- =============================================================================

-- A-7 待审批队列（按提交时间升序，最久未处理的排在最前）
SELECT r.reservation_id, u.real_name, u.user_no, l.lab_name,
       r.reserve_date, r.start_slot, r.end_slot,
       DATEDIFF(NOW(), r.created_at) AS pending_days
FROM reservation r
JOIN sys_user u ON u.user_id = r.user_id
JOIN lab l      ON l.lab_id = r.lab_id
WHERE r.status = 'PENDING'
ORDER BY r.created_at ASC;

-- A-8 违约用户清单（含累计扣分，用于权限管理决策）
SELECT u.user_no, u.real_name, u.violation_count,
       COUNT(v.violation_id)                                      AS violation_times,
       GROUP_CONCAT(DISTINCT v.type ORDER BY v.type SEPARATOR '/') AS types,
       MAX(v.recorded_at)                                         AS last_time
FROM sys_user u
JOIN violation v ON v.user_id = u.user_id
GROUP BY u.user_id, u.user_no, u.real_name, u.violation_count
ORDER BY u.violation_count DESC, violation_times DESC;

-- A-9 实验室可用时段（给定日期，返回每个实验室被占用的时段位图）
--    结果供前端把"已被占用的时段"置灰，是预约表单的核心数据源。
SELECT l.lab_id, l.lab_name,
       GROUP_CONCAT(DISTINCT CONCAT(r.start_slot, '-', r.end_slot) ORDER BY r.start_slot SEPARATOR ',') AS busy_ranges
FROM lab l
LEFT JOIN reservation r
       ON r.lab_id = l.lab_id
      AND r.reserve_date = DATE_ADD(CURDATE(), INTERVAL 1 DAY)
      AND r.status IN ('PENDING', 'APPROVED')
WHERE l.status = 1
GROUP BY l.lab_id, l.lab_name
ORDER BY l.lab_id;

-- =============================================================================
--  校园实验室预约与设备管理系统 —— 业务规则约束（触发器 / 视图）
--  依赖：01-schema.sql
--  版本：v1.0    作者：李鹏（2024141460031）    日期：2026-12-01
--
--  设计原则：能由 CHECK 声明式表达的（取值范围、长度、大小关系）一律用 CHECK；
--  需要跨行、跨表判断的（时段冲突、容量、状态联动、计数累加）才用触发器。
--  触发器只做"数据库不可让渡的一致性底线"，面向用户的友好提示仍由应用层给出。
-- =============================================================================

USE lab_reservation;

-- =============================================================================
--  一、触发器
-- =============================================================================

-- -----------------------------------------------------------------------------
-- T1 预约前置校验（INSERT）
--    校验四件事：日期窗口、实验室是否开放、人数是否超容量、时段是否冲突。
--    报错信息前缀 BR-xx 与 PRD 中的业务规则编号一一对应，便于追溯。
-- -----------------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_reservation_bi;
DELIMITER $$
CREATE TRIGGER trg_reservation_bi
BEFORE INSERT ON reservation
FOR EACH ROW
BEGIN
    DECLARE v_capacity SMALLINT;
    DECLARE v_lab_status TINYINT;
    DECLARE v_conflict INT DEFAULT 0;
    DECLARE v_banned INT DEFAULT 0;
    DECLARE v_open_s TIME;
    DECLARE v_open_e TIME;
    DECLARE v_book_s TIME;
    DECLARE v_book_e TIME;

    -- BR-01 同一用户被停用后不可再发起预约
    SELECT status INTO v_banned FROM sys_user WHERE user_id = NEW.user_id;
    IF v_banned = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-01: 账号已停用，无法发起预约';
    END IF;

    -- BR-02 / BR-03 预约日期窗口：不得早于当天，且最多提前 14 天。
    -- @SEED_MODE 为测试数据装载专用的受控旁路（见 03-seed.sql），
    -- 仅用于灌入历史流水以支撑趋势分析；正常业务连接不会设置该变量。
    IF COALESCE(@SEED_MODE, 0) = 0 THEN
        IF NEW.reserve_date < CURDATE() THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-02: 预约日期不能早于今天';
        END IF;
        IF NEW.reserve_date > DATE_ADD(CURDATE(), INTERVAL 14 DAY) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-03: 仅可预约未来 14 天内的时段';
        END IF;
    END IF;

    -- BR-04 实验室必须处于开放状态，且人数不超过额定容量
    SELECT capacity, status, open_start, open_end
      INTO v_capacity, v_lab_status, v_open_s, v_open_e
      FROM lab WHERE lab_id = NEW.lab_id;
    IF v_lab_status = 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-04: 该实验室已停用，不接受预约';
    END IF;
    IF NEW.attendee_count > v_capacity THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-04: 使用人数超过实验室额定容量';
    END IF;

    -- BR-09 预约时段必须完整落在实验室开放窗口内
    -- 把 slot 编号映射回真实起止时刻再比较，避免"实验室 13:00 才开放、却约到 08:00 时段"。
    SET v_book_s = ELT(NEW.start_slot, '08:00:00', '10:00:00', '13:00:00', '15:00:00', '17:00:00', '19:00:00');
    SET v_book_e = ELT(NEW.end_slot,   '10:00:00', '12:00:00', '15:00:00', '17:00:00', '19:00:00', '21:00:00');
    IF v_book_s < v_open_s OR v_book_e > v_open_e THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-09: 预约时段超出实验室开放时间';
    END IF;

    -- BR-05 时段冲突：同一实验室、同一日期、状态有效（PENDING/APPROVED）且闭区间相交
    SELECT COUNT(*) INTO v_conflict
      FROM reservation r
     WHERE r.lab_id = NEW.lab_id
       AND r.reserve_date = NEW.reserve_date
       AND r.status IN ('PENDING', 'APPROVED')
       AND r.start_slot <= NEW.end_slot
       AND r.end_slot >= NEW.start_slot;
    IF v_conflict > 0 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-05: 该时段已被占用，请选择其他时段';
    END IF;
END$$
DELIMITER ;

-- -----------------------------------------------------------------------------
-- T2 预约修改校验（UPDATE）
--    与 T1 同口径，但冲突检测需排除自身记录。
--    状态流转白名单：违反状态机的更新直接拒绝。
-- -----------------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_reservation_bu;
DELIMITER $$
CREATE TRIGGER trg_reservation_bu
BEFORE UPDATE ON reservation
FOR EACH ROW
BEGIN
    DECLARE v_capacity SMALLINT;
    DECLARE v_lab_status TINYINT;
    DECLARE v_conflict INT DEFAULT 0;
    DECLARE v_open_s TIME;
    DECLARE v_open_e TIME;
    DECLARE v_book_s TIME;
    DECLARE v_book_e TIME;
    DECLARE v_schedule_changed BOOLEAN;

    SET v_schedule_changed = NEW.reserve_date <> OLD.reserve_date
         OR NEW.start_slot <> OLD.start_slot OR NEW.end_slot <> OLD.end_slot;
    IF NEW.lab_id <> OLD.lab_id THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-06: 改期时不能变更实验室';
    END IF;

    IF OLD.status IN ('REJECTED', 'CANCELLED', 'FINISHED')
       AND (NEW.status <> OLD.status OR v_schedule_changed OR NEW.attendee_count <> OLD.attendee_count) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-06: 该预约已终结，不能改期或变更状态';
    END IF;

    IF NEW.status <> OLD.status THEN
        IF NOT ((OLD.status = 'PENDING' AND NEW.status IN ('APPROVED', 'REJECTED', 'CANCELLED'))
             OR (OLD.status = 'APPROVED' AND NEW.status IN ('PENDING', 'FINISHED', 'CANCELLED'))) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-06: 不允许该预约状态流转';
        END IF;
        IF NEW.status IN ('APPROVED', 'REJECTED') AND NOT EXISTS (
            SELECT 1 FROM approval WHERE reservation_id = OLD.reservation_id AND decision = NEW.status
        ) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-06: 该预约缺少匹配的审批结论';
        END IF;
        IF NEW.status = 'PENDING' AND EXISTS (
            SELECT 1 FROM approval WHERE reservation_id = OLD.reservation_id
        ) THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-06: 重新审批前需移除原审批结论';
        END IF;
    END IF;

    IF v_schedule_changed OR NEW.attendee_count <> OLD.attendee_count THEN
        IF NEW.status <> 'PENDING' THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-06: 改期后预约须重新审批';
        END IF;
        IF COALESCE(@SEED_MODE, 0) = 0 THEN
            IF NEW.reserve_date < CURDATE() THEN
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-02: 预约日期不能早于今天';
            END IF;
            IF NEW.reserve_date > DATE_ADD(CURDATE(), INTERVAL 14 DAY) THEN
                SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-03: 仅可预约未来 14 天内的时段';
            END IF;
        END IF;

        SELECT capacity, status, open_start, open_end
          INTO v_capacity, v_lab_status, v_open_s, v_open_e
          FROM lab WHERE lab_id = NEW.lab_id;
        IF v_lab_status = 0 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-04: 该实验室已停用，不接受预约';
        END IF;
        IF NEW.attendee_count > v_capacity THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-04: 使用人数超过实验室额定容量';
        END IF;
        SET v_book_s = ELT(NEW.start_slot, '08:00:00', '10:00:00', '13:00:00', '15:00:00', '17:00:00', '19:00:00');
        SET v_book_e = ELT(NEW.end_slot,   '10:00:00', '12:00:00', '15:00:00', '17:00:00', '19:00:00', '21:00:00');
        IF v_book_s < v_open_s OR v_book_e > v_open_e THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-09: 预约时段超出实验室开放时间';
        END IF;
    END IF;

    IF v_schedule_changed THEN
        SELECT COUNT(*) INTO v_conflict
          FROM reservation r
         WHERE r.lab_id = NEW.lab_id
           AND r.reserve_date = NEW.reserve_date
           AND r.reservation_id <> NEW.reservation_id
           AND r.status IN ('PENDING', 'APPROVED')
           AND r.start_slot <= NEW.end_slot
           AND r.end_slot >= NEW.start_slot;
        IF v_conflict > 0 THEN
            SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-05: 该时段已被占用，请选择其他时段';
        END IF;
    END IF;

END$$
DELIMITER ;

-- -----------------------------------------------------------------------------
-- T3 审批写入后同步预约状态
--    以触发器而非应用层做同步，保证无论从哪个入口审批，预约状态都不会与审批结论脱节。
-- -----------------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_approval_ai;
DELIMITER $$
CREATE TRIGGER trg_approval_ai
AFTER INSERT ON approval
FOR EACH ROW
BEGIN
    UPDATE reservation
       SET status = NEW.decision
     WHERE reservation_id = NEW.reservation_id
       AND status = 'PENDING';
    IF ROW_COUNT() <> 1 THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'BR-06: 只有待审批的预约可以写入审批结论';
    END IF;
END$$
DELIMITER ;

-- -----------------------------------------------------------------------------
-- T4 违规记录写入后累加违约分值
--    BR-07：累计违约分值达到 3 分，自动停用账号（status = 0）。
-- -----------------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_violation_ai;
DELIMITER $$
CREATE TRIGGER trg_violation_ai
AFTER INSERT ON violation
FOR EACH ROW
BEGIN
    -- MySQL 按赋值顺序处理，先原子累加，再用更新后的列值判断是否停用。
    UPDATE sys_user
       SET violation_count = violation_count + NEW.points,
           status = IF(violation_count >= 3, 0, status)
     WHERE user_id = NEW.user_id;
END$$
DELIMITER ;

-- -----------------------------------------------------------------------------
-- T5 报修单状态联动设备状态
--    REPORTED / PROCESSING → 设备转 MAINTENANCE；DONE / CLOSED → 设备转回 NORMAL。
--    报废设备（SCRAPPED）不参与联动，保证资产状态不可被维修流程意外复活。
-- -----------------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_maintenance_au;
DELIMITER $$
CREATE TRIGGER trg_maintenance_au
AFTER UPDATE ON maintenance
FOR EACH ROW
BEGIN
    IF NEW.status <> OLD.status THEN
        IF NEW.status IN ('REPORTED', 'PROCESSING') THEN
            UPDATE device SET status = 'MAINTENANCE'
             WHERE device_id = NEW.device_id AND status <> 'SCRAPPED';
        ELSEIF NEW.status IN ('DONE', 'CLOSED') THEN
            UPDATE device SET status = 'NORMAL'
             WHERE device_id = NEW.device_id AND status = 'MAINTENANCE'
               AND NOT EXISTS (
                   SELECT 1 FROM maintenance
                    WHERE device_id = NEW.device_id AND status IN ('REPORTED', 'PROCESSING')
               );
        END IF;
    END IF;
END$$
DELIMITER ;

-- -----------------------------------------------------------------------------
-- T6 报修单创建即置设备为维修中
-- -----------------------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_maintenance_ai;
DELIMITER $$
CREATE TRIGGER trg_maintenance_ai
AFTER INSERT ON maintenance
FOR EACH ROW
BEGIN
    IF NEW.status IN ('REPORTED', 'PROCESSING') THEN
        UPDATE device SET status = 'MAINTENANCE'
         WHERE device_id = NEW.device_id AND status = 'NORMAL';
    END IF;
END$$
DELIMITER ;

-- =============================================================================
--  二、视图（统计与分析的复用查询层，口径集中定义，避免各处各写一套）
-- =============================================================================

-- V1 实验室使用统计：预约次数、预约时长（小时）、通过率
--    口径：
--      预约次数 = 非取消/非拒绝的预约单数（status IN PENDING,APPROVED,FINISHED）
--      使用时长 = 已通过/已完成的时段数 × 2 小时（每时段固定 2 小时）
--      通过率   = 审批通过数 / 已审批总数（分母不含 PENDING 与 CANCELLED）
DROP VIEW IF EXISTS v_lab_usage;
CREATE VIEW v_lab_usage AS
SELECT l.lab_id,
       l.lab_code,
       l.lab_name,
       l.building,
       COUNT(r.reservation_id)                                        AS reservation_cnt,
       COALESCE(SUM(CASE WHEN r.status IN ('APPROVED', 'FINISHED')
                         THEN (r.end_slot - r.start_slot + 1) * 2 ELSE 0 END), 0) AS used_hours,
       (SELECT COUNT(*) FROM approval a
          JOIN reservation r2 ON r2.reservation_id = a.reservation_id
         WHERE r2.lab_id = l.lab_id AND r2.status IN ('APPROVED', 'REJECTED', 'FINISHED')
           AND a.decision = 'APPROVED')                               AS approved_cnt,
       (SELECT COUNT(*) FROM approval a
          JOIN reservation r2 ON r2.reservation_id = a.reservation_id
         WHERE r2.lab_id = l.lab_id AND r2.status IN ('APPROVED', 'REJECTED', 'FINISHED')) AS decided_cnt
FROM lab l
LEFT JOIN reservation r
       ON r.lab_id = l.lab_id
      AND r.status IN ('PENDING', 'APPROVED', 'FINISHED')
GROUP BY l.lab_id, l.lab_code, l.lab_name, l.building;

-- V2 设备健康状况：按分类汇总总数、完好数、完好率
DROP VIEW IF EXISTS v_device_health;
CREATE VIEW v_device_health AS
SELECT c.category_id,
       c.category_name,
       COUNT(d.device_id)                                             AS total_cnt,
       SUM(CASE WHEN d.status = 'NORMAL' THEN 1 ELSE 0 END)           AS normal_cnt,
       SUM(CASE WHEN d.status = 'MAINTENANCE' THEN 1 ELSE 0 END)      AS maintaining_cnt,
       SUM(CASE WHEN d.status = 'SCRAPPED' THEN 1 ELSE 0 END)         AS scrapped_cnt,
       ROUND(SUM(CASE WHEN d.status = 'NORMAL' THEN 1 ELSE 0 END) * 100.0
             / NULLIF(SUM(CASE WHEN d.status IN ('NORMAL', 'MAINTENANCE') THEN 1 ELSE 0 END), 0), 2)
                                                                      AS intact_rate
FROM device_category c
LEFT JOIN device d ON d.category_id = c.category_id
GROUP BY c.category_id, c.category_name
-- 一级分类为汇总节点，本身不挂设备，其 total_cnt 恒为 0；
-- 过滤掉可避免前端出现"完好率 NULL"的空分类行。
HAVING COUNT(d.device_id) > 0;

-- V3 预约热力图基础视图：把"时段区间"展开为逐时段记录（周一=1 … 周日=7）
--    MySQL 8 递归 CTE 生成 1..6 的时段序列，与预约区间做连接，实现"一单多格"。
DROP VIEW IF EXISTS v_reservation_heatmap;
CREATE VIEW v_reservation_heatmap AS
WITH RECURSIVE slot_seq (slot) AS (
    SELECT 1
    UNION ALL
    SELECT slot + 1 FROM slot_seq WHERE slot < 6
)
SELECT WEEKDAY(r.reserve_date) + 1 AS weekday,
       s.slot                      AS slot,
       r.lab_id,
       COUNT(*)                    AS booking_cnt,
       COUNT(DISTINCT r.user_id)   AS user_cnt
FROM reservation r
JOIN slot_seq s
  ON s.slot >= r.start_slot AND s.slot <= r.end_slot
WHERE r.status IN ('PENDING', 'APPROVED', 'FINISHED')
GROUP BY WEEKDAY(r.reserve_date) + 1, s.slot, r.lab_id;

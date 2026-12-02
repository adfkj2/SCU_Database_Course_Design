package edu.scu.lab.mapper;

import edu.scu.lab.dto.*;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.util.List;

/**
 * 统计与分析查询。
 * 每条 SQL 均取自 `db/04-analytics.sql`，保证"界面数值可用脚本复算"这一验收准则。
 */
@Mapper
public interface AnalyticsMapper {

    /** M-1 / M-2 / M-4 的一次性取数。 */
    @Select("""
            SELECT
              COALESCE(SUM(reservation_cnt), 0)                                                             AS reservationTotal,
              COALESCE(SUM(used_hours), 0)                                                                  AS totalHours,
              COALESCE(SUM(approved_cnt), 0)                                                                 AS approvedCnt,
              COALESCE(SUM(decided_cnt), 0)                                                                  AS decidedCnt,
              (SELECT COUNT(*) FROM device WHERE status = 'NORMAL')                                          AS normalCnt,
              (SELECT COUNT(*) FROM device WHERE status IN ('NORMAL','MAINTENANCE'))                         AS activeCnt,
              (SELECT COUNT(*) FROM reservation WHERE status = 'PENDING')                                    AS pendingCount
            FROM v_lab_usage
            """)
    StatsOverviewVO overview();

    /** M-3 实验室使用排行（来自视图 v_lab_usage，口径集中在视图里）。 */
    @Select("""
            SELECT lab_id, lab_code, lab_name, building, reservation_cnt AS reservationCount,
                   used_hours AS usedHours, approved_cnt AS approvedCnt, decided_cnt AS decidedCnt
              FROM v_lab_usage
             ORDER BY reservation_cnt DESC, used_hours DESC
            """)
    List<LabUsageVO> labUsage();

    /**
     * 热力图原始格值：把一单多时段展开为逐时段计数。
     * 递归 CTE 生成 1..6 的时段序列，与预约闭区间连接，实现"一单多格"。
     */
    @Select("""
            <script>
            WITH RECURSIVE seq (slot) AS (
                SELECT 1 UNION ALL SELECT slot + 1 FROM seq WHERE slot &lt; 6
            )
            SELECT WEEKDAY(r.reserve_date) + 1 AS weekday, s.slot AS slot, COUNT(*) AS cnt
              FROM reservation r
              JOIN seq s ON s.slot BETWEEN r.start_slot AND r.end_slot
             WHERE r.status IN ('PENDING','APPROVED','FINISHED')
               AND r.reserve_date BETWEEN #{startDate} AND #{endDate}
             <if test="labId != null">AND r.lab_id = #{labId}</if>
             GROUP BY WEEKDAY(r.reserve_date) + 1, s.slot
             ORDER BY weekday, slot
            </script>
            """)
    List<HeatCell> heatmap(@Param("labId") Integer labId,
                           @Param("startDate") LocalDate startDate,
                           @Param("endDate") LocalDate endDate);

    /** 故障排行：未结单记录计入故障次数，但不参与平均修复时长。 */
    @Select("""
            SELECT d.device_code AS deviceCode, d.device_name AS deviceName,
                   c.category_name AS categoryName, l.lab_name AS labName,
                   COUNT(m.maintenance_id) AS faultCount,
                   ROUND(SUM(m.cost), 2) AS totalCost,
                   ROUND(AVG(CASE WHEN m.finish_time IS NOT NULL
                                  THEN TIMESTAMPDIFF(HOUR, m.report_time, m.finish_time) END), 1) AS avgFixHours
              FROM maintenance m
              JOIN device d          ON d.device_id = m.device_id
              JOIN device_category c ON c.category_id = d.category_id
              JOIN lab l             ON l.lab_id = d.lab_id
             GROUP BY d.device_id, d.device_code, d.device_name, c.category_name, l.lab_name
             ORDER BY faultCount DESC, totalCost DESC
             LIMIT #{limit}
            """)
    List<FaultRankVO> faultRanking(@Param("limit") int limit);

    /** 月度故障趋势：只返回有数据的月份，缺月由 Service 补 0。 */
    @Select("""
            SELECT DATE_FORMAT(m.report_time, '%Y-%m') AS month,
                   COUNT(*) AS faultCount,
                   ROUND(SUM(m.cost), 2) AS totalCost,
                   ROUND(AVG(CASE WHEN m.finish_time IS NOT NULL
                                  THEN TIMESTAMPDIFF(HOUR, m.report_time, m.finish_time) END), 1) AS avgFixHours
              FROM maintenance m
             WHERE m.report_time >= DATE_SUB(CURDATE(), INTERVAL 6 MONTH)
             GROUP BY DATE_FORMAT(m.report_time, '%Y-%m')
             ORDER BY month
            """)
    List<FaultTrendVO> faultTrend();
}

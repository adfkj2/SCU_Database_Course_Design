package edu.scu.lab.mapper;

import edu.scu.lab.dto.MaintenanceVO;
import edu.scu.lab.entity.Maintenance;
import org.apache.ibatis.annotations.*;

import java.math.BigDecimal;
import java.util.List;

@Mapper
public interface MaintenanceMapper {

    String VO_SELECT = """
            SELECT m.maintenance_id, m.device_id, d.device_code, d.device_name,
                   d.lab_id, l.lab_name,
                   m.reporter_id, ru.real_name AS reporter_name,
                   m.fault_type, m.fault_desc, m.report_time,
                   m.handler_id, hu.real_name AS handler_name,
                   m.status, m.finish_time, m.cost,
                   CASE WHEN m.finish_time IS NULL THEN NULL
                        ELSE ROUND(TIMESTAMPDIFF(MINUTE, m.report_time, m.finish_time) / 60, 1)
                   END AS fix_hours
              FROM maintenance m
              JOIN device   d  ON d.device_id  = m.device_id
              JOIN lab      l  ON l.lab_id     = d.lab_id
              JOIN sys_user ru ON ru.user_id   = m.reporter_id
              LEFT JOIN sys_user hu ON hu.user_id = m.handler_id
            """;

    @Select("""
            <script>
            """ + VO_SELECT + """
             WHERE 1 = 1
             <if test="status != null and status != ''">AND m.status = #{status}</if>
             <if test="labId != null">AND d.lab_id = #{labId}</if>
             <if test="deviceId != null">AND m.device_id = #{deviceId}</if>
             <if test="reporterId != null">AND m.reporter_id = #{reporterId}</if>
             <if test="manageBy != null">AND l.manager_id = #{manageBy}</if>
             ORDER BY FIELD(m.status, 'REPORTED', 'PROCESSING', 'DONE', 'CLOSED'), m.report_time DESC
             LIMIT #{offset}, #{size}
            </script>
            """)
    List<MaintenanceVO> page(@Param("status") String status, @Param("labId") Integer labId,
                             @Param("deviceId") Long deviceId, @Param("reporterId") Long reporterId,
                             @Param("manageBy") Long manageBy,
                             @Param("offset") int offset, @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*)
              FROM maintenance m
              JOIN device d ON d.device_id = m.device_id
              JOIN lab    l ON l.lab_id    = d.lab_id
             WHERE 1 = 1
             <if test="status != null and status != ''">AND m.status = #{status}</if>
             <if test="labId != null">AND d.lab_id = #{labId}</if>
             <if test="deviceId != null">AND m.device_id = #{deviceId}</if>
             <if test="reporterId != null">AND m.reporter_id = #{reporterId}</if>
             <if test="manageBy != null">AND l.manager_id = #{manageBy}</if>
            </script>
            """)
    long countPage(@Param("status") String status, @Param("labId") Integer labId,
                   @Param("deviceId") Long deviceId, @Param("reporterId") Long reporterId,
                   @Param("manageBy") Long manageBy);

    @Select(VO_SELECT + " WHERE m.maintenance_id = #{id}")
    MaintenanceVO findVoById(@Param("id") Long id);

    @Select("SELECT * FROM maintenance WHERE maintenance_id = #{id}")
    Maintenance findById(@Param("id") Long id);

    @Select("""
            SELECT d.device_id
              FROM device d JOIN maintenance m ON m.device_id = d.device_id
             WHERE m.maintenance_id = #{id}
             FOR UPDATE OF d
            """)
    Long lockDeviceByMaintenanceId(@Param("id") Long id);

    /** 数据级权限判定所需：这条报修对应实验室的负责人。 */
    @Select("""
            SELECT l.manager_id
              FROM maintenance m
              JOIN device d ON d.device_id = m.device_id
              JOIN lab    l ON l.lab_id    = d.lab_id
             WHERE m.maintenance_id = #{id}
            """)
    Long findLabManagerId(@Param("id") Long id);

    @Insert("""
            INSERT INTO maintenance (device_id, reporter_id, fault_type, fault_desc, status)
            VALUES (#{deviceId}, #{reporterId}, #{faultType}, #{faultDesc}, 'REPORTED')
            """)
    @Options(useGeneratedKeys = true, keyProperty = "maintenanceId")
    int insert(Maintenance m);

    /** 派单：只有 REPORTED 可流转到 PROCESSING，条件更新避免并发重复派单。 */
    @Update("""
            UPDATE maintenance SET handler_id = #{handlerId}, status = 'PROCESSING'
             WHERE maintenance_id = #{id} AND status = 'REPORTED'
            """)
    int assign(@Param("id") Long id, @Param("handlerId") Long handlerId);

    /** 结单：只有 PROCESSING 可结单，finish_time 由服务端时间写入，避免前后端时钟偏差。 */
    @Update("""
            UPDATE maintenance
               SET status = 'DONE', finish_time = NOW(), cost = #{cost}
             WHERE maintenance_id = #{id} AND status = 'PROCESSING'
            """)
    int finish(@Param("id") Long id, @Param("cost") BigDecimal cost);

}

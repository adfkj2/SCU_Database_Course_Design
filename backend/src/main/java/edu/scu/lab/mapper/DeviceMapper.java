package edu.scu.lab.mapper;

import edu.scu.lab.dto.DeviceVO;
import edu.scu.lab.entity.Device;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface DeviceMapper {

    @Select("""
            <script>
            SELECT d.device_id, d.device_code, d.device_name, d.category_id, c.category_name,
                   d.lab_id, l.lab_name, d.model, d.vendor, d.purchase_date, d.price, d.status, d.remark
              FROM device d
              JOIN device_category c ON c.category_id = d.category_id
              JOIN lab l             ON l.lab_id = d.lab_id
             WHERE 1 = 1
             <if test="categoryId != null">AND d.category_id = #{categoryId}</if>
             <if test="labId != null">AND d.lab_id = #{labId}</if>
             <if test="status != null and status != ''">AND d.status = #{status}</if>
             <if test="keyword != null and keyword != ''">
               AND (d.device_name LIKE CONCAT('%', #{keyword}, '%')
                    OR d.device_code LIKE CONCAT('%', #{keyword}, '%'))
             </if>
             ORDER BY d.device_id
             LIMIT #{offset}, #{size}
            </script>
            """)
    List<DeviceVO> page(@Param("categoryId") Integer categoryId, @Param("labId") Integer labId,
                        @Param("status") String status, @Param("keyword") String keyword,
                        @Param("offset") int offset, @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*) FROM device d WHERE 1 = 1
             <if test="categoryId != null">AND d.category_id = #{categoryId}</if>
             <if test="labId != null">AND d.lab_id = #{labId}</if>
             <if test="status != null and status != ''">AND d.status = #{status}</if>
             <if test="keyword != null and keyword != ''">
               AND (d.device_name LIKE CONCAT('%', #{keyword}, '%')
                    OR d.device_code LIKE CONCAT('%', #{keyword}, '%'))
             </if>
            </script>
            """)
    long countPage(@Param("categoryId") Integer categoryId, @Param("labId") Integer labId,
                   @Param("status") String status, @Param("keyword") String keyword);

    @Select("SELECT * FROM device WHERE device_id = #{id}")
    Device findById(@Param("id") Long id);

    @Select("SELECT * FROM device WHERE device_id = #{id} FOR UPDATE")
    Device lockById(@Param("id") Long id);

    @Insert("""
            INSERT INTO device (device_code, device_name, category_id, lab_id, model, vendor,
                                purchase_date, price, status, remark)
            VALUES (#{deviceCode}, #{deviceName}, #{categoryId}, #{labId}, #{model}, #{vendor},
                    #{purchaseDate}, COALESCE(#{price}, 0), COALESCE(#{status}, 'NORMAL'), #{remark})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "deviceId")
    int insert(Device device);

    @Update("""
            UPDATE device SET device_code = #{deviceCode}, device_name = #{deviceName},
                   category_id = #{categoryId}, lab_id = #{labId}, model = #{model}, vendor = #{vendor},
                   purchase_date = #{purchaseDate}, price = #{price}, remark = #{remark}
             WHERE device_id = #{deviceId}
            """)
    int update(Device device);

    @Update("UPDATE device SET status = 'SCRAPPED', remark = #{remark} WHERE device_id = #{id} AND status <> 'SCRAPPED'")
    int scrap(@Param("id") Long id, @Param("remark") String remark);

    @Delete("DELETE FROM device WHERE device_id = #{id}")
    int delete(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM maintenance WHERE device_id = #{id} AND status IN ('REPORTED','PROCESSING')")
    int countOpenMaintenance(@Param("id") Long id);
}

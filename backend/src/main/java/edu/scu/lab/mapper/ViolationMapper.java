package edu.scu.lab.mapper;

import edu.scu.lab.dto.ViolationVO;
import edu.scu.lab.entity.Violation;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface ViolationMapper {

    String VO_SELECT = """
            SELECT v.violation_id, v.user_id, u.username, u.real_name AS user_name, u.user_no,
                   v.reservation_id, v.type, v.description, v.points,
                   v.recorded_by, ru.real_name AS recorder_name, v.recorded_at,
                   u.violation_count AS user_violation_count, u.status AS user_status
              FROM violation v
              JOIN sys_user u  ON u.user_id  = v.user_id
              LEFT JOIN sys_user ru ON ru.user_id = v.recorded_by
            """;

    @Select("""
            <script>
            """ + VO_SELECT + """
             WHERE 1 = 1
             <if test="userId != null">AND v.user_id = #{userId}</if>
             <if test="type != null and type != ''">AND v.type = #{type}</if>
             ORDER BY v.recorded_at DESC, v.violation_id DESC
             LIMIT #{offset}, #{size}
            </script>
            """)
    List<ViolationVO> page(@Param("userId") Long userId, @Param("type") String type,
                           @Param("offset") int offset, @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*) FROM violation v WHERE 1 = 1
             <if test="userId != null">AND v.user_id = #{userId}</if>
             <if test="type != null and type != ''">AND v.type = #{type}</if>
            </script>
            """)
    long countPage(@Param("userId") Long userId, @Param("type") String type);

    @Select(VO_SELECT + " WHERE v.violation_id = #{id}")
    ViolationVO findVoById(@Param("id") Long id);

    @Insert("""
            INSERT INTO violation (user_id, reservation_id, type, description, points, recorded_by)
            VALUES (#{userId}, #{reservationId}, #{type}, #{description}, #{points}, #{recordedBy})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "violationId")
    int insert(Violation v);

    @Select("SELECT COUNT(*) FROM violation WHERE reservation_id = #{reservationId} AND type = #{type}")
    long countByReservationAndType(@Param("reservationId") Long reservationId, @Param("type") String type);
}

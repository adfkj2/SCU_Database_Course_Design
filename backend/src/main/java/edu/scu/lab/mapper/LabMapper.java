package edu.scu.lab.mapper;

import edu.scu.lab.dto.LabVO;
import edu.scu.lab.entity.Lab;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface LabMapper {

    @Select("SELECT * FROM lab WHERE lab_id = #{id}")
    Lab findById(@Param("id") Integer id);

    /**
     * 行级排他锁。预约提交时先锁实验室行，把同一实验室的并发提交串行化，
     * 这是 SPEC-02 6.7 并发策略的第一层保障（第二层是触发器复查）。
     */
    @Select("SELECT * FROM lab WHERE lab_id = #{id} FOR UPDATE")
    Lab lockById(@Param("id") Integer id);

    @Select("""
            <script>
            SELECT l.lab_id, l.lab_code, l.lab_name, l.building, l.room_no, l.capacity, l.lab_type,
                   l.open_start, l.open_end, l.status, l.manager_id, u.real_name AS manager_name,
                   l.description
              FROM lab l
              LEFT JOIN sys_user u ON u.user_id = l.manager_id
             WHERE 1 = 1
             <if test="building != null and building != ''">AND l.building = #{building}</if>
             <if test="labType != null and labType != ''">AND l.lab_type = #{labType}</if>
             <if test="minCapacity != null">AND l.capacity &gt;= #{minCapacity}</if>
             <if test="onlyOpen">AND l.status = 1</if>
             ORDER BY l.lab_id
             LIMIT #{offset}, #{size}
            </script>
            """)
    List<LabVO> page(@Param("building") String building, @Param("labType") String labType,
                     @Param("minCapacity") Integer minCapacity, @Param("onlyOpen") boolean onlyOpen,
                     @Param("offset") int offset, @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*) FROM lab l WHERE 1 = 1
             <if test="building != null and building != ''">AND l.building = #{building}</if>
             <if test="labType != null and labType != ''">AND l.lab_type = #{labType}</if>
             <if test="minCapacity != null">AND l.capacity &gt;= #{minCapacity}</if>
             <if test="onlyOpen">AND l.status = 1</if>
            </script>
            """)
    long countPage(@Param("building") String building, @Param("labType") String labType,
                   @Param("minCapacity") Integer minCapacity, @Param("onlyOpen") boolean onlyOpen);

    @Select("""
            SELECT l.lab_id, l.lab_code, l.lab_name, l.building, l.room_no, l.capacity, l.lab_type,
                   l.open_start, l.open_end, l.status, l.manager_id, u.real_name AS manager_name, l.description
              FROM lab l LEFT JOIN sys_user u ON u.user_id = l.manager_id
             WHERE l.lab_id = #{id}
            """)
    LabVO findVoById(@Param("id") Integer id);

    @Insert("""
            INSERT INTO lab (lab_code, lab_name, building, room_no, capacity, lab_type,
                             open_start, open_end, status, manager_id, description)
            VALUES (#{labCode}, #{labName}, #{building}, #{roomNo}, #{capacity}, #{labType},
                    #{openStart}, #{openEnd}, COALESCE(#{status}, 1), #{managerId}, #{description})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "labId")
    int insert(Lab lab);

    @Update("""
            UPDATE lab SET lab_code = #{labCode}, lab_name = #{labName}, building = #{building},
                   room_no = #{roomNo}, capacity = #{capacity}, lab_type = #{labType},
                   open_start = #{openStart}, open_end = #{openEnd}, status = #{status},
                   manager_id = #{managerId}, description = #{description}
             WHERE lab_id = #{labId}
            """)
    int update(Lab lab);

    @Delete("DELETE FROM lab WHERE lab_id = #{id}")
    int delete(@Param("id") Integer id);

    /** 数据级权限判定：当前用户是否为该实验室的负责管理员。 */
    @Select("SELECT COUNT(*) FROM lab WHERE lab_id = #{labId} AND manager_id = #{userId}")
    int countManagedBy(@Param("labId") Integer labId, @Param("userId") Long userId);
}

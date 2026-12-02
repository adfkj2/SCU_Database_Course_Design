package edu.scu.lab.mapper;

import edu.scu.lab.dto.AnnouncementVO;
import edu.scu.lab.entity.Announcement;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface AnnouncementMapper {

    @Select("""
            <script>
            SELECT a.announcement_id, a.title, a.content, a.publisher_id, u.real_name AS publisher_name,
                   a.category, a.is_top, a.publish_time, a.status
              FROM announcement a
              JOIN sys_user u ON u.user_id = a.publisher_id
             WHERE a.status = 1
             <if test="category != null and category != ''">AND a.category = #{category}</if>
             ORDER BY a.is_top DESC, a.publish_time DESC
             LIMIT #{offset}, #{size}
            </script>
            """)
    List<AnnouncementVO> page(@Param("category") String category,
                              @Param("offset") int offset, @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*) FROM announcement a WHERE a.status = 1
             <if test="category != null and category != ''">AND a.category = #{category}</if>
            </script>
            """)
    long countPage(@Param("category") String category);

    @Insert("""
            INSERT INTO announcement (title, content, publisher_id, category, is_top, status)
            VALUES (#{title}, #{content}, #{publisherId}, #{category}, COALESCE(#{isTop}, 0), COALESCE(#{status}, 1))
            """)
    @Options(useGeneratedKeys = true, keyProperty = "announcementId")
    int insert(Announcement announcement);

    @Update("""
            UPDATE announcement SET title = #{title}, content = #{content}, category = #{category},
                   is_top = #{isTop}, status = #{status}
             WHERE announcement_id = #{announcementId}
            """)
    int update(Announcement announcement);

    @Select("SELECT * FROM announcement WHERE announcement_id = #{id}")
    Announcement findById(@Param("id") Long id);
}

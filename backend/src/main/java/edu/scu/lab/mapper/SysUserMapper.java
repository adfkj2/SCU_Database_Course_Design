package edu.scu.lab.mapper;

import edu.scu.lab.dto.UserVO;
import edu.scu.lab.entity.SysUser;
import org.apache.ibatis.annotations.*;

import java.util.List;

@Mapper
public interface SysUserMapper {

    @Select("SELECT * FROM sys_user WHERE user_id = #{id}")
    SysUser findById(@Param("id") Long id);

    @Select("SELECT user_id FROM sys_user WHERE user_id = #{id} FOR UPDATE")
    Long lockId(@Param("id") Long id);

    @Select("SELECT * FROM sys_user WHERE username = #{username}")
    SysUser findByUsername(@Param("username") String username);

    @Select("SELECT r.role_code FROM user_role ur JOIN role r ON r.role_id = ur.role_id " +
            "WHERE ur.user_id = #{userId} ORDER BY r.role_id")
    List<String> findRoleCodes(@Param("userId") Long userId);

    @Select("SELECT COUNT(*) FROM sys_user WHERE user_no = #{v}")
    int countByUserNo(@Param("v") String v);

    @Select("SELECT COUNT(*) FROM sys_user WHERE username = #{v}")
    int countByUsername(@Param("v") String v);

    @Select("SELECT COUNT(*) FROM sys_user WHERE email = #{v}")
    int countByEmail(@Param("v") String v);

    @Insert("""
            INSERT INTO sys_user (username, password_hash, real_name, user_no, email, phone, dept)
            VALUES (#{username}, #{passwordHash}, #{realName}, #{userNo}, #{email}, #{phone}, #{dept})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "userId")
    int insert(SysUser user);

    /** 角色授予：一条语句完成"查角色ID + 绑定"，避免两次往返。 */
    @Insert("""
            INSERT INTO user_role (user_id, role_id)
            SELECT #{userId}, role_id FROM role WHERE role_code = #{roleCode}
            """)
    int grantRole(@Param("userId") Long userId, @Param("roleCode") String roleCode);

    @Update("""
            UPDATE sys_user SET phone = #{phone}, email = #{email}, dept = #{dept}
            WHERE user_id = #{userId}
            """)
    int updateProfile(@Param("userId") Long userId, @Param("phone") String phone,
                      @Param("email") String email, @Param("dept") String dept);

    @Select("""
            <script>
            SELECT u.user_id, u.username, u.real_name, u.user_no, u.email, u.phone, u.dept,
                   u.status, u.violation_count
              FROM sys_user u
             WHERE 1 = 1
             <if test="keyword != null and keyword != ''">
               AND (u.real_name LIKE CONCAT('%', #{keyword}, '%')
                    OR u.user_no LIKE CONCAT('%', #{keyword}, '%')
                    OR u.email LIKE CONCAT('%', #{keyword}, '%'))
             </if>
             <if test="roleCode != null and roleCode != ''">
               AND EXISTS (SELECT 1 FROM user_role ur JOIN role r ON r.role_id = ur.role_id
                            WHERE ur.user_id = u.user_id AND r.role_code = #{roleCode})
             </if>
             ORDER BY u.user_id
             LIMIT #{offset}, #{size}
            </script>
            """)
    List<UserVO> page(@Param("keyword") String keyword, @Param("roleCode") String roleCode,
                      @Param("offset") int offset, @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*) FROM sys_user u WHERE 1 = 1
             <if test="keyword != null and keyword != ''">
               AND (u.real_name LIKE CONCAT('%', #{keyword}, '%')
                    OR u.user_no LIKE CONCAT('%', #{keyword}, '%')
                    OR u.email LIKE CONCAT('%', #{keyword}, '%'))
             </if>
             <if test="roleCode != null and roleCode != ''">
               AND EXISTS (SELECT 1 FROM user_role ur JOIN role r ON r.role_id = ur.role_id
                            WHERE ur.user_id = u.user_id AND r.role_code = #{roleCode})
             </if>
            </script>
            """)
    long countPage(@Param("keyword") String keyword, @Param("roleCode") String roleCode);

    @Update("UPDATE sys_user SET status = #{status} WHERE user_id = #{userId}")
    int updateStatus(@Param("userId") Long userId, @Param("status") Integer status);

    @Delete("DELETE FROM user_role WHERE user_id = #{userId}")
    int deleteRoles(@Param("userId") Long userId);

    @Update("UPDATE sys_user SET password_hash = #{hash} WHERE user_id = #{userId}")
    int updatePassword(@Param("userId") Long userId, @Param("hash") String hash);

    @Update("""
            UPDATE sys_user
               SET real_name = #{realName}, dept = #{dept}, email = #{email}, phone = #{phone}
             WHERE user_id = #{userId}
            """)
    int updateByAdmin(@Param("userId") Long userId, @Param("realName") String realName,
                      @Param("dept") String dept, @Param("email") String email,
                      @Param("phone") String phone);

    @Select("SELECT COUNT(*) FROM role WHERE role_code = #{code}")
    int countRole(@Param("code") String code);

    @Select("SELECT role_code FROM role ORDER BY role_id")
    List<String> listRoleCodes();

    /** 校验手机号/邮箱是否被他人占用（排除自身）。 */
    @Select("SELECT COUNT(*) FROM sys_user WHERE email = #{email} AND user_id <> #{userId}")
    int countEmailExcluding(@Param("email") String email, @Param("userId") Long userId);
}

package edu.scu.lab.mapper;

import edu.scu.lab.dto.ReservationVO;
import edu.scu.lab.entity.Reservation;
import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface ReservationMapper {

    /**
     * 时段冲突计数。与触发器 trg_reservation_bi 的口径完全一致：
     * 同一实验室、同一日期、状态为 PENDING/APPROVED、闭区间相交。
     * 应用层用它给出友好提示，数据库层用它做最终拦截。
     */
    @Select("""
            <script>
            SELECT COUNT(*) FROM reservation r
             WHERE r.lab_id = #{labId}
               AND r.reserve_date = #{reserveDate}
               AND r.status IN ('PENDING', 'APPROVED')
               AND r.start_slot &lt;= #{endSlot}
               AND r.end_slot &gt;= #{startSlot}
             <if test="excludeId != null">AND r.reservation_id &lt;&gt; #{excludeId}</if>
            </script>
            """)
    int countConflict(@Param("labId") Integer labId,
                      @Param("reserveDate") LocalDate reserveDate,
                      @Param("startSlot") Integer startSlot,
                      @Param("endSlot") Integer endSlot,
                      @Param("excludeId") Long excludeId);

    @Insert("""
            INSERT INTO reservation (user_id, lab_id, reserve_date, start_slot, end_slot,
                                     purpose, attendee_count, status)
            VALUES (#{userId}, #{labId}, #{reserveDate}, #{startSlot}, #{endSlot},
                    #{purpose}, #{attendeeCount}, COALESCE(#{status}, 'PENDING'))
            """)
    @Options(useGeneratedKeys = true, keyProperty = "reservationId")
    int insert(Reservation reservation);

    @Insert("""
            <script>
            INSERT INTO reservation_device (reservation_id, device_id, quantity) VALUES
            <foreach collection="deviceIds" item="did" separator=",">
                (#{reservationId}, #{did}, 1)
            </foreach>
            </script>
            """)
    int insertDevices(@Param("reservationId") Long reservationId,
                      @Param("deviceIds") List<Long> deviceIds);

    @Delete("DELETE FROM reservation_device WHERE reservation_id = #{id}")
    int deleteDevices(@Param("id") Long id);

    @Select("SELECT * FROM reservation WHERE reservation_id = #{id}")
    Reservation findById(@Param("id") Long id);

    /** 抢占用：审批/取消前锁定该行，配合"条件更新 + 影响行数"判断是否抢占成功。 */
    @Select("SELECT * FROM reservation WHERE reservation_id = #{id} FOR UPDATE")
    Reservation lockById(@Param("id") Long id);

    @Select("""
            SELECT r.reservation_id, r.user_id, u.real_name AS user_name, r.lab_id, l.lab_name,
                   r.reserve_date, r.start_slot, r.end_slot, r.purpose, r.attendee_count,
                   r.status, r.created_at,
                   a.decision AS approval_decision, a.comment AS approval_comment,
                   au.real_name AS approver_name, a.approved_at
              FROM reservation r
              JOIN sys_user u ON u.user_id = r.user_id
              JOIN lab l      ON l.lab_id = r.lab_id
              LEFT JOIN approval a  ON a.reservation_id = r.reservation_id
              LEFT JOIN sys_user au ON au.user_id = a.approver_id
             WHERE r.reservation_id = #{id}
            """)
    ReservationVO findVoById(@Param("id") Long id);

    @Select("""
            <script>
            SELECT r.reservation_id, r.user_id, u.real_name AS user_name, r.lab_id, l.lab_name,
                   r.reserve_date, r.start_slot, r.end_slot, r.purpose, r.attendee_count,
                   r.status, r.created_at,
                   a.decision AS approval_decision, a.comment AS approval_comment,
                   au.real_name AS approver_name, a.approved_at
              FROM reservation r
              JOIN sys_user u ON u.user_id = r.user_id
              JOIN lab l      ON l.lab_id = r.lab_id
              LEFT JOIN approval a  ON a.reservation_id = r.reservation_id
              LEFT JOIN sys_user au ON au.user_id = a.approver_id
             WHERE 1 = 1
             <if test="userId != null">AND r.user_id = #{userId}</if>
             <if test="manageBy != null">AND l.manager_id = #{manageBy}</if>
             <if test="labId != null">AND r.lab_id = #{labId}</if>
             <if test="status != null and status != ''">AND r.status = #{status}</if>
             <if test="startDate != null">AND r.reserve_date &gt;= #{startDate}</if>
             <if test="endDate != null">AND r.reserve_date &lt;= #{endDate}</if>
             ORDER BY r.reserve_date DESC, r.start_slot DESC
             LIMIT #{offset}, #{size}
            </script>
            """)
    List<ReservationVO> page(@Param("userId") Long userId, @Param("manageBy") Long manageBy,
                             @Param("labId") Integer labId, @Param("status") String status,
                             @Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate,
                             @Param("offset") int offset, @Param("size") int size);

    @Select("""
            <script>
            SELECT COUNT(*) FROM reservation r JOIN lab l ON l.lab_id = r.lab_id WHERE 1 = 1
             <if test="userId != null">AND r.user_id = #{userId}</if>
             <if test="manageBy != null">AND l.manager_id = #{manageBy}</if>
             <if test="labId != null">AND r.lab_id = #{labId}</if>
             <if test="status != null and status != ''">AND r.status = #{status}</if>
             <if test="startDate != null">AND r.reserve_date &gt;= #{startDate}</if>
             <if test="endDate != null">AND r.reserve_date &lt;= #{endDate}</if>
            </script>
            """)
    long countPage(@Param("userId") Long userId, @Param("manageBy") Long manageBy,
                   @Param("labId") Integer labId, @Param("status") String status,
                   @Param("startDate") LocalDate startDate, @Param("endDate") LocalDate endDate);

    /** 条件更新：返回 0 表示状态已被他人改变，调用方据此返回 409。 */
    @Update("""
            UPDATE reservation SET status = #{status}
             WHERE reservation_id = #{id} AND status IN ('PENDING', 'APPROVED')
            """)
    int updateStatusIfActive(@Param("id") Long id, @Param("status") String status);

    @Update("UPDATE reservation SET status = 'FINISHED' WHERE reservation_id = #{id} AND status = 'APPROVED'")
    int finish(@Param("id") Long id);

    @Update("""
            UPDATE reservation
               SET reserve_date = #{reserveDate}, start_slot = #{startSlot},
                   end_slot = #{endSlot}, purpose = #{purpose},
                   attendee_count = #{attendeeCount}, status = 'PENDING'
             WHERE reservation_id = #{id}
            """)
    int reschedule(@Param("id") Long id, @Param("reserveDate") LocalDate reserveDate,
                   @Param("startSlot") Integer startSlot, @Param("endSlot") Integer endSlot,
                   @Param("purpose") String purpose, @Param("attendeeCount") Integer attendeeCount);

    /** 某实验室某日已被占用的时段区间，供可用时段接口使用。 */
    @Select("""
            SELECT start_slot AS startSlot, end_slot AS endSlot, status
              FROM reservation
             WHERE lab_id = #{labId} AND reserve_date = #{date}
               AND status IN ('PENDING', 'APPROVED')
            """)
    List<Reservation> findBookedRanges(@Param("labId") Integer labId, @Param("date") LocalDate date);

    /** 待审批队列：按提交时间升序，附带等待天数。 */
    @Select("""
            <script>
            SELECT r.reservation_id, r.user_id, u.real_name AS user_name, r.lab_id, l.lab_name,
                   r.reserve_date, r.start_slot, r.end_slot, r.purpose, r.attendee_count,
                   r.status, r.created_at, DATEDIFF(NOW(), r.created_at) AS pending_days
              FROM reservation r
              JOIN sys_user u ON u.user_id = r.user_id
              JOIN lab l      ON l.lab_id = r.lab_id
             WHERE r.status = 'PENDING'
             <if test="manageBy != null">AND l.manager_id = #{manageBy}</if>
             <if test="labId != null">AND r.lab_id = #{labId}</if>
             ORDER BY r.created_at ASC
            </script>
            """)
    List<ReservationVO> listPending(@Param("manageBy") Long manageBy, @Param("labId") Integer labId);
}

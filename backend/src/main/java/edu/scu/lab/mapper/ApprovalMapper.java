package edu.scu.lab.mapper;

import edu.scu.lab.entity.Approval;
import org.apache.ibatis.annotations.*;

@Mapper
public interface ApprovalMapper {

    /**
     * 插入审批结论。预约状态由触发器 trg_approval_ai 同步，
     * 因此这里不再重复 UPDATE reservation，避免两处逻辑不一致。
     * 依赖 uk_approval_res 唯一约束拒绝重复审批（40902）。
     */
    @Insert("""
            INSERT INTO approval (reservation_id, approver_id, decision, comment)
            VALUES (#{reservationId}, #{approverId}, #{decision}, #{comment})
            """)
    @Options(useGeneratedKeys = true, keyProperty = "approvalId")
    int insert(Approval approval);

    @Select("SELECT * FROM approval WHERE reservation_id = #{id}")
    Approval findByReservationId(@Param("id") Long id);

    /**
     * 改期时清除原审批结论。原因：uk_approval_res 保证一次预约只有一条审批记录，
     * 若不清除，重新审批会撞唯一约束（40902），而 FR-12 要求改期后重新审批。
     */
    @Delete("DELETE FROM approval WHERE reservation_id = #{id}")
    int deleteByReservation(@Param("id") Long id);

    @Select("SELECT COUNT(*) FROM approval")
    long countAll();
}

package edu.scu.lab.dto;

import edu.scu.lab.common.SlotTime;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 预约展示对象。审批信息平铺在字段中，避免前端多层取值。
 */
@Data
public class ReservationVO {

    private Long reservationId;
    private Long userId;
    private String userName;
    private Integer labId;
    private String labName;
    private LocalDate reserveDate;
    private Integer startSlot;
    private Integer endSlot;
    private String purpose;
    private Integer attendeeCount;
    private String status;
    private LocalDateTime createdAt;

    /** 审批信息（LEFT JOIN，未审批时为 null） */
    private String approvalDecision;
    private String approvalComment;
    private String approverName;
    private LocalDateTime approvedAt;

    /** 待办视图专用：已等待天数 */
    private Integer pendingDays;

    public String getTimeRange() {
        if (startSlot == null || endSlot == null) {
            return null;
        }
        return SlotTime.rangeLabel(startSlot, endSlot);
    }

    public Integer getDurationHours() {
        if (startSlot == null || endSlot == null) {
            return null;
        }
        return SlotTime.durationHours(startSlot, endSlot);
    }
}

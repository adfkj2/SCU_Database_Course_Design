package edu.scu.lab.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Approval {
    private Long approvalId;
    private Long reservationId;
    private Long approverId;
    /** APPROVED / REJECTED */
    private String decision;
    private String comment;
    private LocalDateTime approvedAt;
}

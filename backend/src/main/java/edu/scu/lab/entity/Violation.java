package edu.scu.lab.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Violation {
    private Long violationId;
    private Long userId;
    private Long reservationId;
    /** NO_SHOW / LATE_CANCEL / OVERDUE_RETURN / DAMAGE / OTHER */
    private String type;
    private String description;
    private Integer points;
    private Long recordedBy;
    private LocalDateTime recordedAt;
}

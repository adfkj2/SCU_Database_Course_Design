package edu.scu.lab.entity;

import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class Reservation {
    private Long reservationId;
    private Long userId;
    private Integer labId;
    private LocalDate reserveDate;
    private Integer startSlot;
    private Integer endSlot;
    private String purpose;
    private Integer attendeeCount;
    /** PENDING / APPROVED / REJECTED / CANCELLED / FINISHED */
    private String status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

package edu.scu.lab.entity;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class Maintenance {
    private Long maintenanceId;
    private Long deviceId;
    private Long reporterId;
    /** HARDWARE / SOFTWARE / NETWORK / OTHER */
    private String faultType;
    private String faultDesc;
    private LocalDateTime reportTime;
    private Long handlerId;
    /** REPORTED / PROCESSING / DONE / CLOSED */
    private String status;
    private LocalDateTime finishTime;
    private java.math.BigDecimal cost;
}

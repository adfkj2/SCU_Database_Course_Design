package edu.scu.lab.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Data
public class MaintenanceVO {
    private Long maintenanceId;
    private Long deviceId;
    private String deviceCode;
    private String deviceName;
    private Integer labId;
    private String labName;
    private Long reporterId;
    private String reporterName;
    private String faultType;
    private String faultDesc;
    private LocalDateTime reportTime;
    private Long handlerId;
    private String handlerName;
    private String status;
    private LocalDateTime finishTime;
    private BigDecimal cost;
    /** 修复时长（小时），未结单时为 null，不参与平均修复时长的分母计算。 */
    private Double fixHours;
}

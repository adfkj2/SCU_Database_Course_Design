package edu.scu.lab.dto;

import lombok.Data;

import java.time.LocalDateTime;

@Data
public class ViolationVO {
    private Long violationId;
    private Long userId;
    private String username;
    private String userName;
    private String userNo;
    private Long reservationId;
    private String type;
    private String typeLabel;
    private String description;
    private Integer points;
    private Long recordedBy;
    private String recorderName;
    private LocalDateTime recordedAt;
    /** 该用户当前累计扣分与账号状态（由触发器维护），便于前端直接展示"是否已被自动停用"。 */
    private Integer userViolationCount;
    private Integer userStatus;
}

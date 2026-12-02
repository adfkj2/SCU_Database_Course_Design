package edu.scu.lab.entity;

import lombok.Data;

import java.time.LocalTime;

@Data
public class Lab {
    private Integer labId;
    private String labCode;
    private String labName;
    private String building;
    private String roomNo;
    private Short capacity;
    private String labType;
    private LocalTime openStart;
    private LocalTime openEnd;
    /** 1 开放，0 停用 */
    private Integer status;
    private Long managerId;
    private String description;
}

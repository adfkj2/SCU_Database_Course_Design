package edu.scu.lab.dto;

import lombok.Data;

import java.time.LocalTime;

@Data
public class LabVO {
    private Integer labId;
    private String labCode;
    private String labName;
    private String building;
    private String roomNo;
    private Integer capacity;
    private String labType;
    private LocalTime openStart;
    private LocalTime openEnd;
    private Integer status;
    private Long managerId;
    private String managerName;
    private String description;
}

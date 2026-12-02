package edu.scu.lab.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class FaultRankVO {
    private String deviceCode;
    private String deviceName;
    private String categoryName;
    private String labName;
    private long faultCount;
    private BigDecimal totalCost;
    private Double avgFixHours;
}

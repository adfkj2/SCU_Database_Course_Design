package edu.scu.lab.dto;

import lombok.Data;

import java.math.BigDecimal;

@Data
public class FaultTrendVO {
    private String month;
    private long faultCount;
    private BigDecimal totalCost;
    private Double avgFixHours;
}

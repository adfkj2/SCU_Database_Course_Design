package edu.scu.lab.dto;

import lombok.Data;

@Data
public class LabUsageVO {
    private Integer labId;
    private String labCode;
    private String labName;
    private String building;
    private Long reservationCount;
    private Long usedHours;
    private Long approvedCnt;
    private Long decidedCnt;

    public Double getPassRate() {
        if (decidedCnt == null || decidedCnt == 0) {
            return null;
        }
        return Math.round(approvedCnt * 10000.0 / decidedCnt) / 100.0;
    }
}

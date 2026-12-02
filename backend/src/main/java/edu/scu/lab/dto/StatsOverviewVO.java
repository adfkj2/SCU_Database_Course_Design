package edu.scu.lab.dto;

import lombok.Data;

/**
 * 指标卡（M-1~M-4）。比率在 Java 侧计算，避免除零与小数点漂移。
 */
@Data
public class StatsOverviewVO {
    private long reservationTotal;
    private long totalHours;
    private long approvedCnt;
    private long decidedCnt;
    private long normalCnt;
    private long activeCnt;
    private long pendingCount;

    private double passRate;
    private double intactRate;

    public void computeRates() {
        this.passRate = decidedCnt == 0 ? 0.0 : Math.round(approvedCnt * 10000.0 / decidedCnt) / 100.0;
        this.intactRate = activeCnt == 0 ? 0.0 : Math.round(normalCnt * 10000.0 / activeCnt) / 100.0;
    }
}

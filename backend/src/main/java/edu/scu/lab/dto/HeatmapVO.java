package edu.scu.lab.dto;

import lombok.Data;

import java.util.ArrayList;
import java.util.List;

/**
 * 热力图数据。matrix 为 7 行（周一~周日）× 6 列（时段 1~6），
 * 可直接映射到 ECharts heatmap 的 [x, y, value]。
 */
@Data
public class HeatmapVO {

    private List<String> weekdays = List.of("周一", "周二", "周三", "周四", "周五", "周六", "周日");
    private List<String> slots = List.of("08-10", "10-12", "13-15", "15-17", "17-19", "19-21");
    private List<List<Long>> matrix = new ArrayList<>();
    private long max;
    private List<Peak> peaks = new ArrayList<>();

    @Data
    public static class Peak {
        private String label;
        private long count;
        private double share;

        public Peak(String label, long count, double share) {
            this.label = label;
            this.count = count;
            this.share = share;
        }
    }
}

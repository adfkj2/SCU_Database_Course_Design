package edu.scu.lab.service;

import edu.scu.lab.dto.*;
import edu.scu.lab.mapper.AnalyticsMapper;
import edu.scu.lab.security.SecurityUtils;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class AnalyticsService {

    private final AnalyticsMapper analyticsMapper;

    public StatsOverviewVO overview() {
        SecurityUtils.requireManager();
        StatsOverviewVO vo = analyticsMapper.overview();
        vo.computeRates();
        return vo;
    }

    public List<LabUsageVO> labUsage() {
        SecurityUtils.requireManager();
        return analyticsMapper.labUsage();
    }

    /**
     * 预约热力图。
     * 默认区间取"近 30 天 ~ 未来 14 天"：既覆盖历史使用规律，也覆盖当前可预约窗口，
     * 否则纯历史数据无法反映"眼下哪些时段最抢手"。
     */
    public HeatmapVO heatmap(Integer labId, LocalDate startDate, LocalDate endDate) {
        SecurityUtils.requireManager();
        LocalDate end = endDate != null ? endDate : LocalDate.now().plusDays(14);
        LocalDate start = startDate != null ? startDate : LocalDate.now().minusDays(30);
        if (start.isAfter(end)) {
            throw new IllegalArgumentException("起始日期不能晚于结束日期");
        }

        List<HeatCell> cells = analyticsMapper.heatmap(labId, start, end);

        long[][] m = new long[7][6];
        long total = 0;
        long max = 0;
        for (HeatCell c : cells) {
            int row = c.getWeekday() - 1;
            int col = c.getSlot() - 1;
            if (row < 0 || row > 6 || col < 0 || col > 5) {
                continue;
            }
            m[row][col] = c.getCnt();
            total += c.getCnt();
            max = Math.max(max, c.getCnt());
        }

        HeatmapVO vo = new HeatmapVO();
        List<List<Long>> matrix = new ArrayList<>(7);
        for (long[] row : m) {
            List<Long> line = new ArrayList<>(6);
            for (long v : row) {
                line.add(v);
            }
            matrix.add(line);
        }
        vo.setMatrix(matrix);
        vo.setMax(max);

        // 峰值结论：把矩阵拉平后取前 5，附占比，直接给管理者"该在什么时候加值班"的答案
        record Cell(int w, int s, long v) {
        }
        List<Cell> flat = new ArrayList<>();
        for (int w = 0; w < 7; w++) {
            for (int s = 0; s < 6; s++) {
                if (m[w][s] > 0) {
                    flat.add(new Cell(w, s, m[w][s]));
                }
            }
        }
        flat.sort(Comparator.comparingLong(Cell::v).reversed());
        List<HeatmapVO.Peak> peaks = new ArrayList<>();
        for (int i = 0; i < Math.min(5, flat.size()); i++) {
            Cell c = flat.get(i);
            String label = String.format("%s 第%d时段", vo.getWeekdays().get(c.w()), c.s() + 1);
            double share = total == 0 ? 0 : Math.round(c.v() * 10000.0 / total) / 100.0;
            peaks.add(new HeatmapVO.Peak(label, c.v(), share));
        }
        vo.setPeaks(peaks);
        return vo;
    }

    public List<FaultRankVO> faultRanking(int limit) {
        SecurityUtils.requireManager();
        int n = Math.min(Math.max(limit, 1), 50);
        return analyticsMapper.faultRanking(n);
    }

    /**
     * 月度故障趋势。数据库只返回有数据的月份，这里补齐最近 6 个月，
     * 保证折线图横轴连续（缺月补 0），否则前端会把两个不相邻月份连成一条线。
     */
    public List<FaultTrendVO> faultTrend() {
        SecurityUtils.requireManager();
        Map<String, FaultTrendVO> byMonth = new LinkedHashMap<>();
        for (FaultTrendVO row : analyticsMapper.faultTrend()) {
            byMonth.put(row.getMonth(), row);
        }
        List<FaultTrendVO> result = new ArrayList<>(6);
        YearMonth cursor = YearMonth.now().minusMonths(5);
        for (int i = 0; i < 6; i++) {
            String key = cursor.plusMonths(i).toString();
            FaultTrendVO row = byMonth.get(key);
            if (row == null) {
                row = new FaultTrendVO();
                row.setMonth(key);
                row.setFaultCount(0);
                row.setTotalCost(java.math.BigDecimal.ZERO);
                row.setAvgFixHours(null);
            }
            result.add(row);
        }
        return result;
    }
}

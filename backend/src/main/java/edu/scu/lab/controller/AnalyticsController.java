package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.dto.*;
import edu.scu.lab.service.AnalyticsService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequiredArgsConstructor
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    @GetMapping("/api/stats/overview")
    public ApiResponse<StatsOverviewVO> overview() {
        return ApiResponse.ok(analyticsService.overview());
    }

    @GetMapping("/api/stats/labs")
    public ApiResponse<List<LabUsageVO>> labUsage() {
        return ApiResponse.ok(analyticsService.labUsage());
    }

    @GetMapping("/api/analytics/heatmap")
    public ApiResponse<HeatmapVO> heatmap(
            @RequestParam(required = false) Integer labId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate) {
        return ApiResponse.ok(analyticsService.heatmap(labId, startDate, endDate));
    }

    @GetMapping("/api/analytics/fault-ranking")
    public ApiResponse<List<FaultRankVO>> faultRanking(@RequestParam(defaultValue = "10") int limit) {
        return ApiResponse.ok(analyticsService.faultRanking(limit));
    }

    @GetMapping("/api/analytics/fault-trend")
    public ApiResponse<List<FaultTrendVO>> faultTrend() {
        return ApiResponse.ok(analyticsService.faultTrend());
    }
}

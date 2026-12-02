package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.MaintenanceVO;
import edu.scu.lab.entity.Maintenance;
import edu.scu.lab.service.MaintenanceService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

@RestController
@RequestMapping("/api/maintenances")
@RequiredArgsConstructor
public class MaintenanceController {

    private final MaintenanceService maintenanceService;

    @GetMapping
    public ApiResponse<PageResult<MaintenanceVO>> list(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) Integer labId,
            @RequestParam(required = false) Long deviceId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(maintenanceService.page(status, labId, deviceId, page, Math.min(Math.max(size, 1), 100)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<MaintenanceVO> report(@RequestBody Maintenance req) {
        return ApiResponse.ok(maintenanceService.report(req));
    }

    @PutMapping("/{id}/assign")
    public ApiResponse<MaintenanceVO> assign(@PathVariable Long id,
                                             @RequestBody(required = false) Map<String, Object> body) {
        Long handlerId = null;
        if (body != null && body.get("handlerId") != null) {
            handlerId = Long.valueOf(String.valueOf(body.get("handlerId")));
        }
        return ApiResponse.ok(maintenanceService.assign(id, handlerId));
    }

    @PutMapping("/{id}/finish")
    public ApiResponse<MaintenanceVO> finish(@PathVariable Long id,
                                             @RequestBody(required = false) Map<String, Object> body) {
        BigDecimal cost = null;
        if (body != null && body.get("cost") != null) {
            cost = new BigDecimal(String.valueOf(body.get("cost")));
        }
        return ApiResponse.ok(maintenanceService.finish(id, cost));
    }
}

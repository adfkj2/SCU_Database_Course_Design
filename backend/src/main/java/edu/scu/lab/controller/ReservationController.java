package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.ReservationCreateRequest;
import edu.scu.lab.dto.ReservationVO;
import edu.scu.lab.security.SecurityUtils;
import edu.scu.lab.service.ReservationService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/reservations")
@RequiredArgsConstructor
public class ReservationController {

    private final ReservationService reservationService;

    @GetMapping
    public ApiResponse<PageResult<ReservationVO>> list(
            @RequestParam(required = false) Integer labId,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(reservationService.list(labId, status, startDate, endDate,
                page, Math.min(Math.max(size, 1), 100)));
    }

    @GetMapping("/{id}")
    public ApiResponse<ReservationVO> detail(@PathVariable Long id) {
        return ApiResponse.ok(reservationService.detail(id));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ReservationVO> create(@Valid @RequestBody ReservationCreateRequest req) {
        return ApiResponse.ok(reservationService.create(req, SecurityUtils.currentUserId()));
    }

    /** 改期：按 FR-12，已通过的预约改期后回到 PENDING，需重新审批。 */
    @PutMapping("/{id}")
    public ApiResponse<ReservationVO> reschedule(@PathVariable Long id,
                                                 @Valid @RequestBody ReservationCreateRequest req) {
        return ApiResponse.ok(reservationService.reschedule(id, req));
    }

    @DeleteMapping("/{id}")
    public ApiResponse<Void> cancel(@PathVariable Long id) {
        reservationService.cancel(id);
        return ApiResponse.ok();
    }

    @PostMapping("/{id}/finish")
    public ApiResponse<Void> finish(@PathVariable Long id) {
        reservationService.finish(id);
        return ApiResponse.ok();
    }
}

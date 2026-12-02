package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.dto.ApprovalRequest;
import edu.scu.lab.dto.ReservationVO;
import edu.scu.lab.service.ApprovalService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/approvals")
@RequiredArgsConstructor
public class ApprovalController {

    private final ApprovalService approvalService;

    @GetMapping("/pending")
    public ApiResponse<List<ReservationVO>> pending(@RequestParam(required = false) Integer labId) {
        return ApiResponse.ok(approvalService.pending(labId));
    }

    @PostMapping
    public ApiResponse<ReservationVO> approve(@Valid @RequestBody ApprovalRequest req) {
        return ApiResponse.ok(approvalService.approve(req));
    }
}

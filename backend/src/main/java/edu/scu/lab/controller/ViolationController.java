package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.ViolationVO;
import edu.scu.lab.entity.Violation;
import edu.scu.lab.service.ViolationService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/violations")
@RequiredArgsConstructor
public class ViolationController {

    private final ViolationService violationService;

    /** 学生自动收敛为"仅本人"，管理员可按 userId 过滤。 */
    @GetMapping
    public ApiResponse<PageResult<ViolationVO>> list(
            @RequestParam(required = false) Long userId,
            @RequestParam(required = false) String type,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(violationService.page(userId, type, page, Math.min(Math.max(size, 1), 100)));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<ViolationVO> record(@RequestBody Violation req) {
        return ApiResponse.ok(violationService.record(req));
    }
}

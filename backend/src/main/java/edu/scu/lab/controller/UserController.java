package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.common.PageResult;
import edu.scu.lab.dto.AdminUserRequest;
import edu.scu.lab.dto.UserVO;
import edu.scu.lab.service.UserAdminService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/users")
@RequiredArgsConstructor
public class UserController {

    private final UserAdminService userAdminService;

    @GetMapping
    public ApiResponse<PageResult<UserVO>> list(
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) String roleCode,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size) {
        return ApiResponse.ok(userAdminService.page(keyword, roleCode, page, Math.min(Math.max(size, 1), 100)));
    }

    @GetMapping("/roles")
    public ApiResponse<List<String>> roles() {
        return ApiResponse.ok(userAdminService.roleCodes());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserVO> create(@Valid @RequestBody AdminUserRequest req) {
        return ApiResponse.ok(userAdminService.create(req));
    }

    @PutMapping("/{id}")
    public ApiResponse<UserVO> update(@PathVariable Long id, @RequestBody AdminUserRequest req) {
        return ApiResponse.ok(userAdminService.update(id, req));
    }

    @PutMapping("/{id}/status")
    public ApiResponse<Void> status(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object v = body == null ? null : body.get("status");
        userAdminService.changeStatus(id, v == null ? null : Integer.valueOf(String.valueOf(v)));
        return ApiResponse.ok();
    }

    @PutMapping("/{id}/password")
    public ApiResponse<Void> resetPassword(@PathVariable Long id, @RequestBody Map<String, Object> body) {
        Object v = body == null ? null : body.get("password");
        userAdminService.resetPassword(id, v == null ? null : String.valueOf(v));
        return ApiResponse.ok();
    }
}

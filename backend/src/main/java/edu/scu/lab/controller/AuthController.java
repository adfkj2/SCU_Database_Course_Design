package edu.scu.lab.controller;

import edu.scu.lab.common.ApiResponse;
import edu.scu.lab.dto.*;
import edu.scu.lab.security.JwtUtil;
import edu.scu.lab.security.SecurityUtils;
import edu.scu.lab.security.TokenBlacklist;
import edu.scu.lab.service.AuthService;
import io.jsonwebtoken.Claims;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;
    private final JwtUtil jwtUtil;
    private final TokenBlacklist tokenBlacklist;

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<UserVO> register(@Valid @RequestBody RegisterRequest req) {
        return ApiResponse.ok(authService.register(req));
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest req) {
        return ApiResponse.ok(authService.login(req));
    }

    @PostMapping("/logout")
    public ApiResponse<Void> logout(@RequestHeader(value = "Authorization", required = false) String header) {
        if (header != null && header.startsWith("Bearer ")) {
            String token = header.substring(7);
            Claims claims = jwtUtil.parse(token);
            if (claims != null && claims.getExpiration() != null) {
                tokenBlacklist.revoke(token, claims.getExpiration().getTime());
            }
        }
        return ApiResponse.ok();
    }

    @GetMapping("/me")
    public ApiResponse<UserVO> me() {
        return ApiResponse.ok(authService.me(SecurityUtils.currentUserId()));
    }

    @PutMapping("/me")
    public ApiResponse<UserVO> updateMe(@RequestBody ProfileRequest req) {
        return ApiResponse.ok(authService.updateProfile(SecurityUtils.currentUserId(),
                req.getPhone(), req.getEmail(), req.getDept()));
    }
}

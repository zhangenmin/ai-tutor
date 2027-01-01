package com.aitutor.system.controller;

import com.aitutor.common.api.ApiResponse;
import com.aitutor.system.dto.LoginRequest;
import com.aitutor.system.dto.LoginResponse;
import com.aitutor.system.dto.UserInfo;
import com.aitutor.system.security.LoginUser;
import com.aitutor.system.service.AuthService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 认证授权接口。
 */
@RestController
@RequestMapping("/api/auth")
@Tag(name = "认证授权", description = "账号登录与当前用户信息")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    @Operation(summary = "账号密码登录", description = "使用租户编码、用户名和密码换取 JWT 访问令牌；该接口为公开接口")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request) {
        return ApiResponse.success(authService.login(request));
    }

    @GetMapping("/me")
    @SecurityRequirement(name = "bearerAuth")
    @Operation(summary = "获取当前登录用户", description = "需要在请求头携带 Authorization: Bearer {token}")
    public ApiResponse<UserInfo> me(@AuthenticationPrincipal LoginUser loginUser) {
        return ApiResponse.success(authService.getCurrentUser(loginUser));
    }
}

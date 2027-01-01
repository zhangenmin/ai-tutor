package com.aitutor.system.service;

import com.aitutor.common.api.ResultCode;
import com.aitutor.common.exception.BusinessException;
import com.aitutor.common.web.TraceIdFilter;
import com.aitutor.system.dto.LoginRequest;
import com.aitutor.system.dto.LoginResponse;
import com.aitutor.system.dto.UserInfo;
import com.aitutor.system.entity.SysTenant;
import com.aitutor.system.entity.SysUser;
import com.aitutor.system.mapper.SysUserMapper;
import com.aitutor.system.security.JwtTokenProvider;
import com.aitutor.system.security.LoginUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;

/**
 * 认证服务：账号密码校验、JWT 签发、当前用户信息查询。
 */
@Service
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);
    private static final int STATUS_ENABLED = 1;
    private static final String BAD_CREDENTIALS_MESSAGE = "租户、用户名或密码错误";

    private final SysTenantService tenantService;
    private final SysUserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;

    public AuthService(SysTenantService tenantService,
                       SysUserMapper userMapper,
                       PasswordEncoder passwordEncoder,
                       JwtTokenProvider jwtTokenProvider) {
        this.tenantService = tenantService;
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtTokenProvider = jwtTokenProvider;
    }

    /**
     * 登录：依次校验租户状态、有效期、用户凭证与账号状态，成功后签发 JWT 并记录最近登录时间。
     * <p>为避免账号与租户枚举，租户不存在、用户不存在与密码错误统一返回同一提示。
     */
    @Transactional
    public LoginResponse login(LoginRequest request) {
        String tenantCode = request.tenantCode().trim();
        String username = request.username().trim();

        SysTenant tenant = tenantService.findByCode(tenantCode);
        if (tenant == null || !Integer.valueOf(STATUS_ENABLED).equals(tenant.getStatus())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, BAD_CREDENTIALS_MESSAGE);
        }
        if (tenant.getExpireAt() != null && tenant.getExpireAt().isBefore(OffsetDateTime.now(ZoneOffset.UTC))) {
            throw new BusinessException(ResultCode.FORBIDDEN, "租户已到期，请联系管理员");
        }

        SysUser user = userMapper.selectForLogin(tenant.getId(), username);
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, BAD_CREDENTIALS_MESSAGE);
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "账号已被停用，请联系管理员");
        }

        OffsetDateTime now = OffsetDateTime.now(ZoneOffset.UTC);
        userMapper.updateLastLoginAt(user.getId(), tenant.getId(), now);

        LoginUser loginUser = new LoginUser(user.getId(), tenant.getId(), user.getUsername(), user.getRoleCode());
        String token = jwtTokenProvider.generateToken(loginUser);

        // 写入 MDC，使本次登录请求的访问日志也携带租户与用户（请求结束时由 TraceIdFilter 统一清理）
        MDC.put(TraceIdFilter.TENANT_ID_MDC_KEY, String.valueOf(tenant.getId()));
        MDC.put(TraceIdFilter.USER_ID_MDC_KEY, String.valueOf(user.getId()));
        log.info("用户登录成功: tenantCode={}, username={}", tenant.getTenantCode(), user.getUsername());

        UserInfo userInfo = new UserInfo(user.getId(), tenant.getId(), tenant.getTenantCode(),
                tenant.getTenantName(), user.getUsername(), user.getNickname(), user.getEmail(),
                user.getRoleCode());
        return new LoginResponse(token, "Bearer", jwtTokenProvider.getExpireSeconds(), userInfo);
    }

    /**
     * 查询当前登录用户的最新信息（依赖 JWT 过滤器写入的租户上下文完成租户隔离）。
     */
    @Transactional(readOnly = true)
    public UserInfo getCurrentUser(LoginUser loginUser) {
        if (loginUser == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED);
        }
        SysUser user = userMapper.selectById(loginUser.userId());
        if (user == null) {
            throw new BusinessException(ResultCode.UNAUTHORIZED, "用户不存在或已被删除");
        }
        if (!Integer.valueOf(STATUS_ENABLED).equals(user.getStatus())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "账号已被停用，请联系管理员");
        }
        SysTenant tenant = tenantService.findById(user.getTenantId());
        String tenantCode = tenant == null ? null : tenant.getTenantCode();
        String tenantName = tenant == null ? null : tenant.getTenantName();
        return new UserInfo(user.getId(), user.getTenantId(), tenantCode, tenantName, user.getUsername(),
                user.getNickname(), user.getEmail(), user.getRoleCode());
    }
}

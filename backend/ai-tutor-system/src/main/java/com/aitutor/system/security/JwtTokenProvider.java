package com.aitutor.system.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;

/**
 * JWT 令牌的签发与校验。
 * <p>启动时校验密钥长度（HMAC-SHA256 至少需要 32 字节），配置缺失时快速失败，
 * 避免以弱密钥或空密钥启动服务。
 */
@Component
public class JwtTokenProvider {

    private static final Logger log = LoggerFactory.getLogger(JwtTokenProvider.class);

    private static final String CLAIM_TENANT_ID = "tenantId";
    private static final String CLAIM_USERNAME = "username";
    private static final String CLAIM_ROLE = "role";
    private static final int MIN_SECRET_BYTES = 32;

    private final JwtProperties properties;
    private final SecretKey secretKey;

    public JwtTokenProvider(JwtProperties properties) {
        this.properties = properties;
        String secret = properties.getSecret();
        if (secret == null || secret.isBlank()
                || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            throw new IllegalStateException("JWT 密钥未正确配置：请设置环境变量 JWT_SECRET，且长度不少于 32 字节");
        }
        if (properties.getExpireMinutes() <= 0) {
            throw new IllegalStateException("JWT 有效期必须大于 0 分钟");
        }
        if (properties.getIssuer() == null || properties.getIssuer().isBlank()) {
            throw new IllegalStateException("JWT 签发者 issuer 不能为空");
        }
        this.secretKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * 为已认证用户签发访问令牌。
     */
    public String generateToken(LoginUser user) {
        Instant now = Instant.now();
        Instant expiration = now.plusSeconds(getExpireSeconds());
        return Jwts.builder()
                .subject(String.valueOf(user.userId()))
                .issuer(properties.getIssuer())
                .claim(CLAIM_TENANT_ID, user.tenantId())
                .claim(CLAIM_USERNAME, user.username())
                .claim(CLAIM_ROLE, user.roleCode())
                .issuedAt(Date.from(now))
                .expiration(Date.from(expiration))
                .signWith(secretKey)
                .compact();
    }

    /**
     * 校验签名、签发者与有效期，并解析出登录用户。
     *
     * @return 校验通过时返回用户信息；令牌无效或过期时返回空
     */
    public Optional<LoginUser> parseToken(String token) {
        if (token == null || token.isBlank()) {
            return Optional.empty();
        }
        try {
            Claims claims = Jwts.parser()
                    .verifyWith(secretKey)
                    .requireIssuer(properties.getIssuer())
                    .build()
                    .parseSignedClaims(token)
                    .getPayload();

            Long userId = Long.valueOf(claims.getSubject());
            Long tenantId = asLong(claims.get(CLAIM_TENANT_ID));
            String username = claims.get(CLAIM_USERNAME, String.class);
            String roleCode = claims.get(CLAIM_ROLE, String.class);
            if (tenantId == null || username == null || roleCode == null) {
                return Optional.empty();
            }
            return Optional.of(new LoginUser(userId, tenantId, username, roleCode));
        } catch (JwtException | IllegalArgumentException ex) {
            log.debug("JWT 校验失败: {}", ex.getMessage());
            return Optional.empty();
        }
    }

    public long getExpireSeconds() {
        return properties.getExpireMinutes() * 60;
    }

    private Long asLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}

package com.hep.qa.security;

import com.hep.qa.common.ApiException;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * JWT 签发与解析工具（HS256）。
 *
 * <p>payload 约定：subject = 用户 id，username / role / mcp（是否必须修改密码）。</p>
 */
@Component
public class JwtUtil {

    private static final Logger log = LoggerFactory.getLogger(JwtUtil.class);

    private static final long ONE_HOUR_MILLIS = 3600_000L;

    /** 与 application.yml 中 app.jwt.secret 的默认值保持一致。 */
    private static final String DEFAULT_SECRET = "change-me-in-production-please-32chars";

    private final byte[] secretBytes;

    private final long expireHours;

    public JwtUtil(@Value("${app.jwt.secret}") String secret,
                   @Value("${app.jwt.expire-hours}") long expireHours) {
        this.secretBytes = secret.getBytes(StandardCharsets.UTF_8);
        this.expireHours = expireHours;
        if (DEFAULT_SECRET.equals(secret)) {
            log.warn("正在使用默认 JWT 密钥，生产环境请设置 APP_JWT_SECRET 环境变量");
        }
    }

    /**
     * 签发 token。
     *
     * @param uid        用户 id
     * @param username   登录名
     * @param role       角色编码（admin / user）
     * @param mustChange 是否必须先修改密码
     * @return JWT 字符串
     */
    public String sign(long uid, String username, String role, boolean mustChange) {
        long now = System.currentTimeMillis();
        return Jwts.builder()
                .setSubject(String.valueOf(uid))
                .claim("username", username)
                .claim("role", role)
                .claim("mcp", mustChange)
                .setIssuedAt(new Date(now))
                .setExpiration(new Date(now + expireHours * ONE_HOUR_MILLIS))
                .signWith(SignatureAlgorithm.HS256, secretBytes)
                .compact();
    }

    /**
     * 解析并校验 token，失败统一抛 401，避免把 jjwt 细节暴露给调用方。
     */
    public JwtPayload parse(String token) {
        if (token == null || token.trim().isEmpty()) {
            throw new ApiException(401, "登录已过期，请重新登录");
        }
        try {
            Claims claims = Jwts.parser()
                    .setSigningKey(secretBytes)
                    .parseClaimsJws(token)
                    .getBody();
            JwtPayload payload = new JwtPayload();
            payload.setUid(Long.parseLong(claims.getSubject()));
            payload.setUsername(claims.get("username", String.class));
            payload.setRole(claims.get("role", String.class));
            Boolean mustChange = claims.get("mcp", Boolean.class);
            payload.setMustChangePassword(mustChange != null && mustChange.booleanValue());
            return payload;
        } catch (Exception ex) {
            throw new ApiException(401, "登录已过期，请重新登录");
        }
    }

    /**
     * token 解析结果。
     */
    public static class JwtPayload {

        private long uid;

        private String username;

        private String role;

        private boolean mustChangePassword;

        public long getUid() {
            return uid;
        }

        public void setUid(long uid) {
            this.uid = uid;
        }

        public String getUsername() {
            return username;
        }

        public void setUsername(String username) {
            this.username = username;
        }

        public String getRole() {
            return role;
        }

        public void setRole(String role) {
            this.role = role;
        }

        public boolean isMustChangePassword() {
            return mustChangePassword;
        }

        public void setMustChangePassword(boolean mustChangePassword) {
            this.mustChangePassword = mustChangePassword;
        }
    }
}

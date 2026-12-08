package com.hep.qa.security;

import com.hep.qa.common.ApiException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * JwtUtil 单元测试：签发 / 解析 roundtrip 与篡改校验。
 */
class JwtUtilTest {

    private final JwtUtil jwtUtil = new JwtUtil("unit-test-secret-key-0123456789abcdef", 2);

    @Test
    void signAndParseRoundTrip() {
        String token = jwtUtil.sign(42L, "alice", "admin", true);
        assertNotNull(token);
        assertEquals(3, token.split("\\.").length, "JWT 应为 header.payload.signature 三段");

        JwtUtil.JwtPayload payload = jwtUtil.parse(token);
        assertEquals(42L, payload.getUid());
        assertEquals("alice", payload.getUsername());
        assertEquals("admin", payload.getRole());
        assertTrue(payload.isMustChangePassword());
    }

    @Test
    void signAndParseRoundTripWithoutMustChange() {
        String token = jwtUtil.sign(7L, "bob", "user", false);
        JwtUtil.JwtPayload payload = jwtUtil.parse(token);
        assertEquals(7L, payload.getUid());
        assertEquals("bob", payload.getUsername());
        assertEquals("user", payload.getRole());
        assertFalse(payload.isMustChangePassword());
    }

    @Test
    void tamperedTokenThrows401() {
        String token = jwtUtil.sign(42L, "alice", "admin", true);
        String[] parts = token.split("\\.");
        char first = parts[2].charAt(0);
        char replacement = first == 'A' ? 'B' : 'A';
        String tampered = parts[0] + "." + parts[1] + "." + replacement + parts[2].substring(1);

        ApiException ex = assertThrows(ApiException.class, () -> jwtUtil.parse(tampered));
        assertEquals(401, ex.getStatus());
        assertEquals("登录已过期，请重新登录", ex.getMessage());
    }

    @Test
    void malformedTokenThrows401() {
        ApiException ex = assertThrows(ApiException.class, () -> jwtUtil.parse("not-a-jwt"));
        assertEquals(401, ex.getStatus());
    }
}

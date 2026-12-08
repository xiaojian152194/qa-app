package com.hep.qa.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * AuthInterceptor 纯单元测试（不启动 Spring 容器）。
 */
class AuthInterceptorTest {

    private final JwtUtil jwtUtil = new JwtUtil("unit-test-secret-key-0123456789abcdef", 2);

    private final AuthInterceptor interceptor = new AuthInterceptor(jwtUtil);

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    void missingAuthorizationReturns401() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertEquals("{\"success\":false,\"errorMsg\":\"未登录或登录已过期\"}", body);
        assertNull(UserContext.get());
    }

    @Test
    void nonBearerAuthorizationReturns401() {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users");
        request.addHeader("Authorization", "Basic abc");
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
    }

    @Test
    void mustChangeUserBlockedFromNonWhitelistedPath() throws Exception {
        String token = jwtUtil.sign(9L, "carol", "user", true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(403, response.getStatus());
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertEquals("{\"success\":false,\"errorMsg\":\"请先修改初始密码\"}", body);
        // 返回 false 时不会触发 afterCompletion，拦截器必须已自行清理 ThreadLocal
        assertNull(UserContext.get(), "403 短响应后 UserContext 不应残留");
    }

    @Test
    void mustChangeUserAllowedOnMe() {
        String token = jwtUtil.sign(9L, "carol", "user", true);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/auth/me");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        CurrentUser currentUser = UserContext.get();
        assertNotNull(currentUser);
        assertEquals(9L, currentUser.getId());
        assertEquals("carol", currentUser.getUsername());
        assertEquals("user", currentUser.getRole());
        assertTrue(currentUser.isMustChangePassword());
    }

    @Test
    void validTokenWithoutMustChangePasses() {
        String token = jwtUtil.sign(11L, "dave", "admin", false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals(200, response.getStatus(), "放行时不应改写响应状态");
    }
}

package com.hep.qa.security;

import com.hep.qa.user.UserEntity;
import com.hep.qa.user.UserRepository;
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
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * AuthInterceptor 纯单元测试（不启动 Spring 容器，UserRepository 用 Mockito 打桩）。
 */
class AuthInterceptorTest {

    private final JwtUtil jwtUtil = new JwtUtil("unit-test-secret-key-0123456789abcdef", 2);

    private final UserRepository userRepository = mock(UserRepository.class);

    private final AuthInterceptor interceptor = new AuthInterceptor(jwtUtil, userRepository);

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
        stubUser(9L, "carol", "user", true, 1);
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
        stubUser(9L, "carol", "user", true, 1);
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
        stubUser(11L, "dave", "admin", false, 1);
        String token = jwtUtil.sign(11L, "dave", "admin", false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/users");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertEquals(200, response.getStatus(), "放行时不应改写响应状态");
    }

    @Test
    void deletedUserReturns401() throws Exception {
        when(userRepository.findById(13L)).thenReturn(null);
        String token = jwtUtil.sign(13L, "ghost", "user", false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/chat/completions");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
        assertEquals("{\"success\":false,\"errorMsg\":\"账号不可用，请重新登录\"}",
                response.getContentAsString(StandardCharsets.UTF_8));
        assertNull(UserContext.get());
    }

    @Test
    void disabledUserReturns401EvenWithValidToken() throws Exception {
        stubUser(12L, "eve", "user", false, 0);
        String token = jwtUtil.sign(12L, "eve", "user", false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/chat/completions");
        request.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(request, response, new Object()));
        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString(StandardCharsets.UTF_8).contains("账号不可用"));
        assertNull(UserContext.get());
    }

    @Test
    void databaseStateOverridesStaleTokenClaims() throws Exception {
        // token 里是 admin 且不要求改密，但库里已被降级为 user 且被重置密码
        stubUser(14L, "frank", "user", true, 1);
        String token = jwtUtil.sign(14L, "frank", "admin", false);

        MockHttpServletResponse blocked = new MockHttpServletResponse();
        MockHttpServletRequest usersRequest = new MockHttpServletRequest("GET", "/api/users");
        usersRequest.addHeader("Authorization", "Bearer " + token);
        assertFalse(interceptor.preHandle(usersRequest, blocked, new Object()));
        assertEquals(403, blocked.getStatus(), "应以数据库的 mustChangePassword 为准");

        MockHttpServletResponse allowed = new MockHttpServletResponse();
        MockHttpServletRequest meRequest = new MockHttpServletRequest("GET", "/api/auth/me");
        meRequest.addHeader("Authorization", "Bearer " + token);
        assertTrue(interceptor.preHandle(meRequest, allowed, new Object()));
        CurrentUser currentUser = UserContext.get();
        assertNotNull(currentUser);
        assertEquals("user", currentUser.getRole(), "应以数据库的角色为准");
        assertTrue(currentUser.isMustChangePassword());
    }

    private void stubUser(long id, String username, String role, boolean mustChange, int status) {
        UserEntity user = new UserEntity();
        user.setId(id);
        user.setUsername(username);
        user.setDisplayName(username);
        user.setPasswordHash("ignored-in-unit-test");
        user.setRoleCode(role);
        user.setMustChangePassword(mustChange);
        user.setStatus(status);
        when(userRepository.findById(id)).thenReturn(user);
    }
}

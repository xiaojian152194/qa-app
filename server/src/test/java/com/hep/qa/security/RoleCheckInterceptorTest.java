package com.hep.qa.security;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.method.HandlerMethod;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * RoleCheckInterceptor 单元测试。
 */
class RoleCheckInterceptorTest {

    private final RoleCheckInterceptor interceptor = new RoleCheckInterceptor();

    @AfterEach
    void clearContext() {
        UserContext.clear();
    }

    @Test
    void normalUserGets403OnAdminMethod() throws Exception {
        HandlerMethod handlerMethod = adminHandlerMethod();
        UserContext.set(new CurrentUser(2L, "user1", "user", false));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertFalse(interceptor.preHandle(new MockHttpServletRequest("GET", "/api/users"), response, handlerMethod));
        assertEquals(403, response.getStatus());
        String body = response.getContentAsString(StandardCharsets.UTF_8);
        assertTrue(body.contains("无权限访问"), "403 响应应提示无权限，实际为：" + body);
        assertTrue(body.contains("\"success\":false"), "错误响应应包含 success=false，实际为：" + body);
    }

    @Test
    void adminPassesOnAdminMethod() throws Exception {
        HandlerMethod handlerMethod = adminHandlerMethod();
        UserContext.set(new CurrentUser(1L, "admin1", "admin", false));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(new MockHttpServletRequest("GET", "/api/users"), response, handlerMethod));
        assertEquals(200, response.getStatus());
    }

    @Test
    void methodWithoutAnnotationPasses() throws Exception {
        Method method = TestController.class.getMethod("publicMethod");
        HandlerMethod handlerMethod = new HandlerMethod(new TestController(), method);
        UserContext.set(new CurrentUser(2L, "user1", "user", false));
        MockHttpServletResponse response = new MockHttpServletResponse();

        assertTrue(interceptor.preHandle(new MockHttpServletRequest("GET", "/api/chat"), response, handlerMethod));
    }

    @Test
    void nonHandlerMethodPasses() {
        // 静态资源等非 HandlerMethod 处理器直接放行，且不读取 UserContext
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertTrue(interceptor.preHandle(new MockHttpServletRequest("GET", "/index.html"), response, new Object()));
        assertNull(UserContext.get());
    }

    private HandlerMethod adminHandlerMethod() throws Exception {
        Method method = TestController.class.getMethod("adminOnly");
        return new HandlerMethod(new TestController(), method);
    }

    /**
     * 测试用 Controller。
     */
    static class TestController {

        @RequireRole("admin")
        public void adminOnly() {
        }

        public void publicMethod() {
        }
    }
}

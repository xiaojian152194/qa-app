package com.hep.qa.security;

import org.springframework.stereotype.Component;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

/**
 * 角色校验拦截器：读取方法或类上的 {@link RequireRole} 注解。
 */
@Component
public class RoleCheckInterceptor implements HandlerInterceptor {

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        // 静态资源等非 Controller 处理器直接放行
        if (!(handler instanceof HandlerMethod)) {
            return true;
        }
        HandlerMethod handlerMethod = (HandlerMethod) handler;
        RequireRole requireRole = handlerMethod.getMethodAnnotation(RequireRole.class);
        if (requireRole == null) {
            requireRole = handlerMethod.getBeanType().getAnnotation(RequireRole.class);
        }
        if (requireRole == null) {
            return true;
        }

        CurrentUser user = UserContext.get();
        if (user == null) {
            // 正常流程下 AuthInterceptor(order=1) 已拦截，这里只做兜底
            JsonResponse.write(response, 401, "未登录");
            return false;
        }
        for (String allowedRole : requireRole.value()) {
            if (allowedRole.equals(user.getRole())) {
                return true;
            }
        }
        JsonResponse.write(response, 403, "无权限访问");
        return false;
    }
}

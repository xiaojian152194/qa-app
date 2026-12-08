package com.hep.qa.security;

import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.stereotype.Component;
import org.springframework.util.ClassUtils;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.lang.reflect.Method;

/**
 * 角色校验拦截器：读取方法或类上的 {@link RequireRole} 注解。
 *
 * <p>使用 {@link AnnotatedElementUtils} 做合并注解查找、{@link ClassUtils#getUserClass(Class)}
 * 还原被代理前的用户类，避免 CGLIB / JDK 代理导致注解丢失。</p>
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
        Class<?> userClass = ClassUtils.getUserClass(handlerMethod.getBeanType());
        Method userMethod = ClassUtils.getMostSpecificMethod(handlerMethod.getMethod(), userClass);

        RequireRole requireRole = AnnotatedElementUtils.findMergedAnnotation(userMethod, RequireRole.class);
        if (requireRole == null) {
            requireRole = AnnotatedElementUtils.findMergedAnnotation(userClass, RequireRole.class);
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

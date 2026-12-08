package com.hep.qa.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * MVC 拦截器注册。静态资源与 SPA fallback 由后续任务负责，本任务不处理。
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final AuthInterceptor authInterceptor;

    private final RoleCheckInterceptor roleCheckInterceptor;

    public WebConfig(AuthInterceptor authInterceptor, RoleCheckInterceptor roleCheckInterceptor) {
        this.authInterceptor = authInterceptor;
        this.roleCheckInterceptor = roleCheckInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(authInterceptor)
                .addPathPatterns("/api/**")
                .excludePathPatterns("/api/auth/login", "/api/health")
                .order(1);
        registry.addInterceptor(roleCheckInterceptor)
                .addPathPatterns("/api/**")
                .order(2);
    }
}

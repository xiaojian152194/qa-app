package com.hep.qa.security;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/**
 * MVC 拦截器、静态资源与 SPA history 路由 fallback。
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
                .excludePathPatterns(
                        "/api/auth/login",
                        "/api/auth/oauth/authorize",
                        "/api/auth/oauth/callback",
                        "/api/health")
                .order(1);
        registry.addInterceptor(roleCheckInterceptor)
                .addPathPatterns("/api/**")
                .order(2);
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        // 前端构建产物默认复制到 classpath:/static/，同时兼容 public 目录
        registry.addResourceHandler("/", "/**")
                .addResourceLocations("classpath:/static/", "classpath:/public/");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        // SPA history 路由：无扩展名且非 /api/** 的路径转发到 index.html。
        // index.html 不存在时由资源处理器返回 404，不影响其它接口。
        registry.addViewController("/{path:^(?!api$)[^\\.]*}")
                .setViewName("forward:/index.html");
        registry.addViewController("/{path:^(?!api$)[^\\.]*}/{sub:[^\\.]*}")
                .setViewName("forward:/index.html");
        registry.addViewController("/{path:^(?!api$)[^\\.]*}/{sub:[^\\.]*}/{sub2:[^\\.]*}")
                .setViewName("forward:/index.html");
    }
}

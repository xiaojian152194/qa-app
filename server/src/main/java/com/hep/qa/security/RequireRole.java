package com.hep.qa.security;

import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 标注接口所需角色，由 {@link RoleCheckInterceptor} 校验。
 *
 * <p>示例：{@code @RequireRole("admin")}</p>
 */
@Target({ElementType.METHOD, ElementType.TYPE})
@Retention(RetentionPolicy.RUNTIME)
@Documented
public @interface RequireRole {

    /**
     * 允许访问的角色编码，命中任意一个即放行。
     */
    String[] value();
}

package com.hep.qa.security;

import com.hep.qa.common.ApiException;
import com.hep.qa.user.UserEntity;
import com.hep.qa.user.UserRepository;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * JWT 鉴权拦截器：解析 Authorization 头并回查数据库确认账号可用，
 * 注入 {@link UserContext}，并强制首登用户先修改密码。
 *
 * <p>角色与是否必须改密以数据库为准（而不是 token 里的旧值），
 * 这样禁用、降级、重置密码都能即时生效。</p>
 */
@Component
public class AuthInterceptor implements HandlerInterceptor {

    private static final String BEARER_PREFIX = "Bearer ";

    /** 强制改密期间仍允许访问的接口（登出、查询自身信息、修改密码）。 */
    private static final Set<String> MUST_CHANGE_WHITELIST = new HashSet<String>(Arrays.asList(
            "/api/auth/change-password",
            "/api/auth/me",
            "/api/auth/logout"
    ));

    private final JwtUtil jwtUtil;

    private final UserRepository userRepository;

    public AuthInterceptor(JwtUtil jwtUtil, UserRepository userRepository) {
        this.jwtUtil = jwtUtil;
        this.userRepository = userRepository;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith(BEARER_PREFIX)) {
            JsonResponse.write(response, 401, "未登录或登录已过期");
            return false;
        }
        String token = header.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            JsonResponse.write(response, 401, "未登录或登录已过期");
            return false;
        }

        JwtUtil.JwtPayload payload;
        try {
            payload = jwtUtil.parse(token);
        } catch (ApiException ex) {
            JsonResponse.write(response, 401, ex.getMessage());
            return false;
        }

        UserEntity user = userRepository.findById(payload.getUid());
        if (user == null || user.getStatus() == 0) {
            JsonResponse.write(response, 401, "账号不可用，请重新登录");
            return false;
        }

        // 以数据库中的最新状态为准，避免 token 签发后禁用 / 降级 / 改密不生效
        CurrentUser currentUser = new CurrentUser(
                user.getId(),
                user.getUsername(),
                user.getRoleCode(),
                user.isMustChangePassword()
        );
        UserContext.set(currentUser);

        if (currentUser.isMustChangePassword() && !MUST_CHANGE_WHITELIST.contains(resolvePath(request))) {
            // preHandle 返回 false 时 Spring 不会回调本拦截器的 afterCompletion，必须自行清理
            UserContext.clear();
            JsonResponse.write(response, 403, "请先修改初始密码");
            return false;
        }
        return true;
    }

    @Override
    public void afterCompletion(HttpServletRequest request, HttpServletResponse response,
                                Object handler, Exception ex) {
        // ThreadLocal 必须清理，避免线程池复用导致身份串号
        UserContext.clear();
    }

    /**
     * 去掉 contextPath，得到与白名单一致的应用内路径。
     */
    private String resolvePath(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String contextPath = request.getContextPath();
        if (uri == null) {
            return "";
        }
        if (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath)) {
            return uri.substring(contextPath.length());
        }
        return uri;
    }
}

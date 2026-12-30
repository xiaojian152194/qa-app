package com.hep.qa.auth;

import com.hep.qa.auth.dto.LoginResponse;
import com.hep.qa.common.ApiException;
import com.hep.qa.config.OAuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/**
 * 统一认证 CAS OAuth2.0 登录入口与回调。
 *
 * <p>全部用户只能通过统一认证登录：回调成功后签发系统自己的 JWT 并写入
 * {@code gjswz-token} 会话 Cookie，随后跳转前端 {@code /oauth/callback} 完成用户信息加载。</p>
 */
@Controller
@RequestMapping("/api/auth/oauth")
public class OAuthController {

    private static final Logger log = LoggerFactory.getLogger(OAuthController.class);

    private static final String STATE_COOKIE = "gjswz-oauth-state";

    private static final String TOKEN_COOKIE = "gjswz-token";

    private final OAuthProperties oauthProperties;

    private final OAuthService oauthService;

    private final OAuthStateStore stateStore;

    private final AuthService authService;

    public OAuthController(OAuthProperties oauthProperties,
                           OAuthService oauthService,
                           OAuthStateStore stateStore,
                           AuthService authService) {
        this.oauthProperties = oauthProperties;
        this.oauthService = oauthService;
        this.stateStore = stateStore;
        this.authService = authService;
    }

    /** 发起统一认证授权：生成一次性 state，重定向到学校统一认证平台 */
    @GetMapping("/authorize")
    public void authorize(@RequestParam(value = "redirect", required = false) String redirect,
                          HttpServletRequest request,
                          HttpServletResponse response) throws IOException {
        String target = sanitizeRedirect(redirect);
        try {
            String state = stateStore.create(target);
            String url = oauthService.buildAuthorizeUrl(state);
            addStateCookie(response, state, 300, request.isSecure());
            response.sendRedirect(url);
        } catch (ApiException ex) {
            log.warn("发起统一认证失败：{}", ex.getMessage());
            redirectLoginError(response, ex.getMessage());
        } catch (Exception ex) {
            log.warn("发起统一认证失败：{}", ex.getClass().getSimpleName());
            redirectLoginError(response, "统一认证登录失败，请稍后重试");
        }
    }

    /** 统一认证回调：校验 state/cookie，code 换 token，拉取用户信息并签发本地 JWT */
    @GetMapping("/callback")
    public void callback(@RequestParam(value = "code", required = false) String code,
                         @RequestParam(value = "state", required = false) String state,
                         HttpServletRequest request,
                         HttpServletResponse response) throws IOException {
        try {
            String queryState = state == null ? "" : state.trim();
            String cookieState = readCookie(request, STATE_COOKIE);
            if (queryState.isEmpty() && (cookieState == null || cookieState.isEmpty())) {
                throw new ApiException(400, "登录请求已失效，请重新发起统一认证");
            }
            if (!queryState.isEmpty() && cookieState != null && !cookieState.isEmpty()
                    && !queryState.equals(cookieState)) {
                throw new ApiException(400, "登录请求校验失败，请重新发起统一认证");
            }
            String effectiveState = !queryState.isEmpty() ? queryState : cookieState;
            String redirect = stateStore.consume(effectiveState);
            if (redirect == null) {
                throw new ApiException(400, "登录请求已失效，请重新发起统一认证");
            }
            if (code == null || code.trim().isEmpty()) {
                throw new ApiException(400, "统一认证未返回授权码");
            }

            OAuthProfile profile = oauthService.fetchProfile(code);
            LoginResponse login = authService.oauthLogin(
                    profile, request.getRemoteAddr(), request.getHeader("User-Agent"));
            addStateCookie(response, "", 0, request.isSecure());
            addTokenCookie(response, login.getToken(), request.isSecure());

            String callbackPath = oauthProperties.getFrontendCallbackPath();
            if (callbackPath == null || !callbackPath.startsWith("/")) {
                callbackPath = "/oauth/callback";
            }
            String target = callbackPath + "?redirect=" + encode(redirect);
            response.sendRedirect(target);
        } catch (ApiException ex) {
            log.warn("统一认证回调失败：{}", ex.getMessage());
            addStateCookie(response, "", 0, request.isSecure());
            redirectLoginError(response, ex.getMessage());
        } catch (Exception ex) {
            log.warn("统一认证回调失败：{}", ex.getClass().getSimpleName());
            addStateCookie(response, "", 0, request.isSecure());
            redirectLoginError(response, "统一认证登录失败，请稍后重试");
        }
    }

    private static String sanitizeRedirect(String redirect) {
        if (redirect == null) {
            return "/chat";
        }
        String value = redirect.trim();
        if (!value.startsWith("/") || value.startsWith("//") || value.contains("\r") || value.contains("\n")) {
            return "/chat";
        }
        return value;
    }

    private static void redirectLoginError(HttpServletResponse response, String message) throws IOException {
        String text = message == null || message.trim().isEmpty() ? "统一认证登录失败，请稍后重试" : message.trim();
        if (text.length() > 120) {
            text = text.substring(0, 120);
        }
        response.sendRedirect("/login?oauth_error=" + encode(text));
    }

    private static String readCookie(HttpServletRequest request, String name) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (name.equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private static void addStateCookie(HttpServletResponse response, String value, int maxAge, boolean secure) {
        StringBuilder cookie = new StringBuilder(STATE_COOKIE).append('=').append(value == null ? "" : value)
                .append("; Path=/api/auth/oauth; HttpOnly; SameSite=Lax; Max-Age=").append(maxAge);
        if (secure) {
            cookie.append("; Secure");
        }
        response.addHeader("Set-Cookie", cookie.toString());
    }

    private static void addTokenCookie(HttpServletResponse response, String token, boolean secure) {
        StringBuilder cookie = new StringBuilder(TOKEN_COOKIE).append('=').append(token == null ? "" : token)
                .append("; Path=/; SameSite=Lax");
        if (secure) {
            cookie.append("; Secure");
        }
        response.addHeader("Set-Cookie", cookie.toString());
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, StandardCharsets.UTF_8.name());
        } catch (Exception ex) {
            return "";
        }
    }
}

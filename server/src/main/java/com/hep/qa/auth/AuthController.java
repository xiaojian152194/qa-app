package com.hep.qa.auth;

import com.hep.qa.auth.dto.ChangePasswordRequest;
import com.hep.qa.auth.dto.LoginRequest;
import com.hep.qa.auth.dto.LoginResponse;
import com.hep.qa.common.ApiResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import javax.validation.Valid;

/**
 * 认证接口。
 */
@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@Valid @RequestBody LoginRequest request,
                                            HttpServletRequest httpRequest) {
        LoginResponse response = authService.login(
                request.getUsername(),
                request.getPassword(),
                httpRequest.getRemoteAddr(),
                httpRequest.getHeader("User-Agent"));
        return ApiResponse.ok(response);
    }

    @GetMapping("/me")
    public ApiResponse<LoginResponse.UserView> me() {
        return ApiResponse.ok(LoginResponse.UserView.from(authService.me()));
    }

    /**
     * 登出：JWT 无状态，前端丢弃 token 即可，这里仅返回成功。
     */
    @PostMapping("/logout")
    public ApiResponse<Void> logout() {
        return ApiResponse.ok(null);
    }

    @PostMapping("/change-password")
    public ApiResponse<LoginResponse> changePassword(@Valid @RequestBody ChangePasswordRequest request) {
        return ApiResponse.ok(authService.changePassword(request.getOldPassword(), request.getNewPassword()));
    }
}

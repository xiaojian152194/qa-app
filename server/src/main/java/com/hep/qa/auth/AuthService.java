package com.hep.qa.auth;

import com.hep.qa.auth.dto.LoginResponse;
import com.hep.qa.common.ApiException;
import com.hep.qa.security.CurrentUser;
import com.hep.qa.security.JwtUtil;
import com.hep.qa.security.UserContext;
import com.hep.qa.user.UserEntity;
import com.hep.qa.user.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;

/**
 * 认证业务：登录、强制改密、查询当前用户。
 */
@Service
public class AuthService {

    private static final int MIN_PASSWORD_LENGTH = 6;

    private final UserRepository userRepository;

    private final LoginRecordRepository loginRecordRepository;

    private final JwtUtil jwtUtil;

    private final PasswordEncoder passwordEncoder;

    public AuthService(UserRepository userRepository,
                       LoginRecordRepository loginRecordRepository,
                       JwtUtil jwtUtil,
                       PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.loginRecordRepository = loginRecordRepository;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
    }

    /**
     * 登录：校验账号状态与密码，成功签发 JWT 并记录登录轨迹。
     */
    public LoginResponse login(String username, String password, String ip, String userAgent) {
        UserEntity user = userRepository.findByUsername(username);
        if (user == null) {
            loginRecordRepository.insert(null, username, false, ip, userAgent, "用户不存在");
            throw new ApiException(401, "用户名或密码错误");
        }
        if (user.getStatus() == 0) {
            // 审计记录保留真实原因，但对外与密码错误统一文案，避免泄漏账号是否存在
            loginRecordRepository.insert(user.getId(), username, false, ip, userAgent, "账号已禁用");
            throw new ApiException(401, "用户名或密码错误");
        }
        if (password == null || !passwordEncoder.matches(password, user.getPasswordHash())) {
            loginRecordRepository.insert(user.getId(), username, false, ip, userAgent, "密码错误");
            throw new ApiException(401, "用户名或密码错误");
        }

        loginRecordRepository.insert(user.getId(), username, true, ip, userAgent, "登录成功");
        userRepository.updateLastLogin(user.getId(), LocalDateTime.now());

        String token = jwtUtil.sign(user.getId(), user.getUsername(), user.getRoleCode(),
                user.isMustChangePassword());
        return new LoginResponse(token, LoginResponse.UserView.from(user));
    }

    /**
     * 修改当前登录用户密码，成功后重新签发不再要求改密的 token。
     */
    public LoginResponse changePassword(String oldPassword, String newPassword) {
        CurrentUser current = UserContext.require();
        UserEntity user = userRepository.findById(current.getId());
        if (user == null) {
            throw new ApiException(401, "用户不存在或会话已失效");
        }
        if (oldPassword == null || !passwordEncoder.matches(oldPassword, user.getPasswordHash())) {
            throw new ApiException(400, "原密码错误");
        }
        if (newPassword == null || newPassword.length() < MIN_PASSWORD_LENGTH) {
            throw new ApiException(400, "新密码长度不能少于 6 位");
        }

        userRepository.updatePassword(user.getId(), passwordEncoder.encode(newPassword), false);

        String token = jwtUtil.sign(user.getId(), user.getUsername(), user.getRoleCode(), false);
        LoginResponse.UserView view = new LoginResponse.UserView(
                user.getId(),
                user.getUsername(),
                user.getDisplayName(),
                user.getRoleCode(),
                false
        );
        return new LoginResponse(token, view);
    }

    /**
     * 查询当前登录用户。
     */
    public UserEntity me() {
        CurrentUser current = UserContext.require();
        UserEntity user = userRepository.findById(current.getId());
        if (user == null) {
            throw new ApiException(401, "用户不存在或会话已失效");
        }
        return user;
    }
}

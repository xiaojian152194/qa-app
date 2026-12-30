package com.hep.qa.auth;

import com.hep.qa.auth.dto.LoginResponse;
import com.hep.qa.common.ApiException;
import com.hep.qa.config.OAuthProperties;
import com.hep.qa.security.CurrentUser;
import com.hep.qa.security.JwtUtil;
import com.hep.qa.security.UserContext;
import com.hep.qa.user.UserEntity;
import com.hep.qa.user.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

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

    private final OAuthProperties oauthProperties;

    private final boolean localLoginEnabled;

    public AuthService(UserRepository userRepository,
                       LoginRecordRepository loginRecordRepository,
                       JwtUtil jwtUtil,
                       PasswordEncoder passwordEncoder,
                       OAuthProperties oauthProperties,
                       @Value("${app.local-login-enabled:false}") boolean localLoginEnabled) {
        this.userRepository = userRepository;
        this.loginRecordRepository = loginRecordRepository;
        this.jwtUtil = jwtUtil;
        this.passwordEncoder = passwordEncoder;
        this.oauthProperties = oauthProperties;
        this.localLoginEnabled = localLoginEnabled;
    }

    /**
     * 登录：校验账号状态与密码，成功签发 JWT 并记录登录轨迹。
     */
    public LoginResponse login(String username, String password, String ip, String userAgent) {
        if (!localLoginEnabled) {
            throw new ApiException(403, "请使用统一认证登录");
        }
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
     * 统一认证登录：首次登录自动创建本地用户（默认普通用户），
     * 白名单账号自动成为管理员；已有账号沿用原角色（白名单会提升为管理员）。
     */
    public LoginResponse oauthLogin(OAuthProfile profile, String ip, String userAgent) {
        String identifier = profile.getIdentifier();
        if (identifier == null || identifier.trim().isEmpty()) {
            throw new ApiException(502, "统一认证未返回用户唯一标识");
        }
        String externalId = identifier.trim();
        String code = profile.getCode() == null ? "" : profile.getCode().trim();
        boolean whitelistedAdmin = oauthProperties.isAdmin(externalId, code);

        UserEntity user = findExistingUser(profile, externalId, code);
        if (user == null) {
            LocalDateTime now = LocalDateTime.now();
            UserEntity created = new UserEntity();
            created.setUsername(externalId);
            created.setDisplayName(profile.getDisplayName());
            // OAuth 用户不提供本地密码，写入不可知的随机 BCrypt 哈希
            created.setPasswordHash(passwordEncoder.encode(UUID.randomUUID().toString()));
            created.setRoleCode(whitelistedAdmin ? "admin" : "user");
            created.setAuthSource("oauth");
            created.setExternalId(externalId);
            created.setStatus(1);
            created.setMustChangePassword(false);
            created.setCreatedAt(now);
            created.setUpdatedAt(now);
            try {
                userRepository.insert(created);
                user = userRepository.findById(created.getId());
            } catch (DuplicateKeyException ex) {
                user = findExistingUser(profile, externalId, code);
                if (user == null) {
                    throw new ApiException(500, "创建本地用户失败，请稍后重试");
                }
            }
        } else {
            if (user.getStatus() == 0) {
                loginRecordRepository.insert(user.getId(), user.getUsername(), false, ip, userAgent, "账号已禁用");
                throw new ApiException(403, "账号已被禁用");
            }
            String role = whitelistedAdmin ? "admin" : user.getRoleCode();
            String displayName = profile.getName() != null && !profile.getName().trim().isEmpty()
                    ? profile.getName().trim()
                    : user.getDisplayName();
            String storedExternalId = user.getExternalId() != null && !user.getExternalId().trim().isEmpty()
                    ? user.getExternalId()
                    : externalId;
            userRepository.updateOAuthProfile(user.getId(), displayName, storedExternalId, role, false);
            user = userRepository.findById(user.getId());
        }

        if (user == null) {
            throw new ApiException(500, "统一认证登录失败，请稍后重试");
        }
        loginRecordRepository.insert(user.getId(), user.getUsername(), true, ip, userAgent, "统一认证登录成功");
        userRepository.updateLastLogin(user.getId(), LocalDateTime.now());

        String token = jwtUtil.sign(user.getId(), user.getUsername(), user.getRoleCode(), false);
        return new LoginResponse(token, LoginResponse.UserView.from(user));
    }

    private UserEntity findExistingUser(OAuthProfile profile, String externalId, String code) {
        Set<String> candidates = new LinkedHashSet<String>();
        if (externalId != null && !externalId.isEmpty()) {
            candidates.add(externalId);
        }
        if (code != null && !code.isEmpty()) {
            candidates.add(code);
        }
        List<String> candidateList = new ArrayList<String>(candidates);
        for (String candidate : candidateList) {
            UserEntity user = userRepository.findByExternalId(candidate);
            if (user != null) {
                return user;
            }
        }
        for (String candidate : candidateList) {
            UserEntity user = userRepository.findByUsername(candidate);
            if (user != null) {
                return user;
            }
        }
        return null;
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

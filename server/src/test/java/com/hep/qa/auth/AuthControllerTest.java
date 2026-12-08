package com.hep.qa.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.hep.qa.user.UserEntity;
import com.hep.qa.user.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 认证接口集成测试（MockMvc + H2 test profile）。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class AuthControllerTest {

    private static final String ADMIN_USERNAME = "admin@inspur.com";

    private static final String ADMIN_PASSWORD = "inspur@inspur.com";

    /** 改密流程专用普通用户，避免污染初始管理员密码 */
    private static final String PWD_USERNAME = "pwdtest@inspur.com";

    private static final String PWD_OLD = "old-pass-123";

    private static final String PWD_NEW = "new-pass-456";

    private static final String DISABLED_USERNAME = "disabled@inspur.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void loginWithCorrectPasswordReturnsToken() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(ADMIN_USERNAME, ADMIN_PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.username").value(ADMIN_USERNAME))
                .andExpect(jsonPath("$.data.user.role").value("admin"))
                .andExpect(jsonPath("$.data.user.mustChangePassword").value(true))
                .andExpect(jsonPath("$.data.user.passwordHash").doesNotExist());
    }

    @Test
    void loginWithWrongPasswordReturns401() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(ADMIN_USERNAME, "wrong-password")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("用户名或密码错误"));
    }

    @Test
    void failedLoginIsRecorded() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(ADMIN_USERNAME, "another-wrong-password")))
                .andExpect(status().isUnauthorized());

        Integer failedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM login_record WHERE username = ? AND success = 0",
                Integer.class, ADMIN_USERNAME);
        assertNotNull(failedCount, "应能查询到失败登录记录");
        assertTrue(failedCount >= 1, "错误密码登录后应至少有一条失败记录，实际为：" + failedCount);
    }

    @Test
    void disabledUserLoginReturns401WithUnifiedMessage() throws Exception {
        ensureUser(DISABLED_USERNAME, "禁用用户", "disabled-pass-123", "user", 0, false);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(DISABLED_USERNAME, "disabled-pass-123")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("用户名或密码错误"));

        // 对外不泄漏账号存在性，但审计记录仍写明真实原因
        String message = jdbcTemplate.queryForObject(
                "SELECT message FROM login_record WHERE username = ? ORDER BY id DESC LIMIT 1",
                String.class, DISABLED_USERNAME);
        assertEquals("账号已禁用", message, "登录记录应保留真实失败原因");
    }

    @Test
    void meWithoutTokenReturns401() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();

        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(body.contains("未登录或登录已过期"), "响应应提示登录过期，实际为：" + body);
    }

    @Test
    void meWithTokenReturnsCurrentUser() throws Exception {
        String token = loginAndGetToken(ADMIN_USERNAME, ADMIN_PASSWORD);
        assertNotNull(token);
        assertFalse(token.isEmpty(), "登录应返回非空 token");

        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value(ADMIN_USERNAME))
                .andExpect(jsonPath("$.data.role").value("admin"))
                .andExpect(jsonPath("$.data.mustChangePassword").value(true));
    }

    @Test
    void changePasswordWithWrongOldPasswordReturns400() throws Exception {
        ensureUser(PWD_USERNAME, "改密测试用户", PWD_OLD, "user", 1, true);
        String token = loginAndGetToken(PWD_USERNAME, PWD_OLD);

        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordBody("wrong-old-password", PWD_NEW)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("原密码错误"));
    }

    @Test
    void changePasswordWithTooShortNewPasswordReturns400() throws Exception {
        ensureUser(PWD_USERNAME, "改密测试用户", PWD_OLD, "user", 1, true);
        String token = loginAndGetToken(PWD_USERNAME, PWD_OLD);

        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordBody(PWD_OLD, "12345")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("新密码长度不能少于 6 位"));
    }

    @Test
    void changePasswordTakesEffectForOldTokenAndNewPasswordWorks() throws Exception {
        ensureUser(PWD_USERNAME, "改密测试用户", PWD_OLD, "user", 1, true);
        String oldToken = loginAndGetToken(PWD_USERNAME, PWD_OLD);

        mockMvc.perform(post("/api/auth/change-password")
                        .header("Authorization", "Bearer " + oldToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(changePasswordBody(PWD_OLD, PWD_NEW)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.token").isNotEmpty())
                .andExpect(jsonPath("$.data.user.username").value(PWD_USERNAME))
                .andExpect(jsonPath("$.data.user.mustChangePassword").value(false));

        // 旧 token 未过期仍可用；拦截器回查数据库，mustChangePassword 已即时变为 false
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + oldToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(PWD_USERNAME))
                .andExpect(jsonPath("$.data.mustChangePassword").value(false));

        // 新密码可以登录，旧密码不再可用
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(PWD_USERNAME, PWD_NEW)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.mustChangePassword").value(false));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(PWD_USERNAME, PWD_OLD)))
                .andExpect(status().isUnauthorized());
    }

    private String loginAndGetToken(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

    /**
     * 测试用账号幂等重建：已存在则重置密码与资料，保证各用例互不依赖执行顺序。
     */
    private void ensureUser(String username, String displayName, String rawPassword,
                            String role, int status, boolean mustChange) {
        UserEntity existing = userRepository.findByUsername(username);
        if (existing == null) {
            UserEntity user = new UserEntity();
            user.setUsername(username);
            user.setDisplayName(displayName);
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
            user.setRoleCode(role);
            user.setStatus(status);
            user.setMustChangePassword(mustChange);
            userRepository.insert(user);
            return;
        }
        userRepository.updatePassword(existing.getId(), passwordEncoder.encode(rawPassword), mustChange);
        userRepository.updateProfile(existing.getId(), displayName, role, status);
    }

    private String loginBody(String username, String password) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("username", username);
        node.put("password", password);
        return objectMapper.writeValueAsString(node);
    }

    private String changePasswordBody(String oldPassword, String newPassword) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("oldPassword", oldPassword);
        node.put("newPassword", newPassword);
        return objectMapper.writeValueAsString(node);
    }
}

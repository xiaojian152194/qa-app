package com.hep.qa.user;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 用户管理接口集成测试（MockMvc + 共享 H2 test profile）。
 *
 * <p>注意：H2 由全部集成测试共享，Task 2 已留下 pwdtest / disabled 等数据，
 * 因此列表断言一律基于唯一 username 过滤或使用相对断言，不写死总数。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class UserControllerTest {

    /** 本测试专用的、已完成首登改密的管理员，用于测试用户管理接口 */
    private static final String ADMIN_USERNAME = "t3_admin@inspur.com";

    private static final String ADMIN_PASSWORD = "t3-admin-pass";

    /** 普通用户，用于验证 403 */
    private static final String USER_USERNAME = "t3_user@inspur.com";

    private static final String USER_PASSWORD = "t3-user-pass";

    /** 初始管理员：保持 must_change_password=1，验证强制改密拦截 */
    private static final String INITIAL_ADMIN_USERNAME = "admin@inspur.com";

    private static final String INITIAL_ADMIN_PASSWORD = "inspur@inspur.com";

    private static final String TIME_PATTERN = "\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUpAccounts() {
        ensureUser(ADMIN_USERNAME, "T3 管理员", ADMIN_PASSWORD, "admin", 1, false);
        ensureUser(USER_USERNAME, "T3 普通用户", USER_PASSWORD, "user", 1, false);
        // 初始管理员必须保持首登改密状态（Task 2 用例与本类强制改密用例都依赖该前提）
        ensureUser(INITIAL_ADMIN_USERNAME, "管理员", INITIAL_ADMIN_PASSWORD, "admin", 1, true);
    }

    @Test
    void adminCreatesUserAndListContainsIt() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        String username = uniqueUsername("t3_created");

        MvcResult createResult = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody(username, "新建用户", "t3-created-pass", "user")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.username").value(username))
                .andExpect(jsonPath("$.data.displayName").value("新建用户"))
                .andExpect(jsonPath("$.data.role").value("user"))
                .andExpect(jsonPath("$.data.status").value(1))
                .andExpect(jsonPath("$.data.mustChangePassword").value(true))
                .andExpect(jsonPath("$.data.passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.createdAt").value(matchesPattern(TIME_PATTERN)))
                .andReturn();
        long id = objectMapper.readTree(resultBody(createResult)).path("data").path("id").asLong();
        assertTrue(id > 0, "创建用户应返回自增 id");

        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "1")
                        .param("size", "100")
                        .param("keyword", username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value((int) id))
                .andExpect(jsonPath("$.data.list[0].username").value(username))
                .andExpect(jsonPath("$.data.list[0].passwordHash").doesNotExist())
                .andExpect(jsonPath("$.data.list[0].createdAt").value(matchesPattern(TIME_PATTERN)));
    }

    @Test
    void duplicateUsernameReturns400() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        String username = uniqueUsername("t3_dup");
        ensureUser(username, "重复用户", "t3-dup-pass", "user", 1, false);

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody(username, "又建一次", "t3-dup-pass", "user")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("用户名已存在"));
    }

    @Test
    void createUserWithInvalidPayloadReturns400() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody("not-an-email", "非法用户名", "t3-pass-123", "user")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("用户名格式不正确，应为邮箱地址"));

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody(uniqueUsername("t3_short"), "短密码", "12345", "user")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));

        mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody(uniqueUsername("t3_role"), "非法角色", "t3-pass-123", "root")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("角色只能是 admin 或 user"));
    }

    @Test
    void normalUserAccessUsersReturns403() throws Exception {
        String token = loginAs(USER_USERNAME, USER_PASSWORD);

        mockMvc.perform(get("/api/users").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("无权限访问"));
    }

    @Test
    void mustChangePasswordAdminCannotAccessUserManagement() throws Exception {
        // 初始管理员首次登录（must_change_password=1）只能访问改密白名单
        String token = loginAs(INITIAL_ADMIN_USERNAME, INITIAL_ADMIN_PASSWORD);

        MvcResult result = mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andReturn();
        String body = resultBody(result);
        assertTrue(body.contains("修改初始密码"), "403 应提示修改初始密码，实际为：" + body);

        // 白名单接口不受影响
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(INITIAL_ADMIN_USERNAME));
    }

    @Test
    void adminCanUpdateAndDeleteOtherUser() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        String username = uniqueUsername("t3_update");
        long id = createUser(token, username, "待修改用户", "t3-update-pass", "user");

        mockMvc.perform(put("/api/users/{id}", id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserBody("已改名用户", "admin", 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value((int) id))
                .andExpect(jsonPath("$.data.displayName").value("已改名用户"))
                .andExpect(jsonPath("$.data.role").value("admin"))
                .andExpect(jsonPath("$.data.status").value(1));

        // 系统还有其他启用管理员，删除这个管理员允许
        mockMvc.perform(delete("/api/users/{id}", id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .param("keyword", username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(0));
    }

    @Test
    void cannotChangeOwnRoleOrStatus() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        long id = userRepository.findByUsername(ADMIN_USERNAME).getId();

        mockMvc.perform(put("/api/users/{id}", id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserBody("T3 管理员", "user", 1)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("不能修改自己的角色或状态"));

        mockMvc.perform(put("/api/users/{id}", id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserBody("T3 管理员", "admin", 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("不能修改自己的角色或状态"));

        // 只改显示名是允许的
        mockMvc.perform(put("/api/users/{id}", id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserBody("T3 管理员改名", "admin", 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.displayName").value("T3 管理员改名"));
    }

    @Test
    void cannotDeleteSelf() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        long id = userRepository.findByUsername(ADMIN_USERNAME).getId();

        mockMvc.perform(delete("/api/users/{id}", id)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("不能删除当前登录账号"));
    }

    @Test
    void missingUserReturns404() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        long missingId = 987654321L;

        mockMvc.perform(put("/api/users/{id}", missingId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(updateUserBody("不存在的用户", "user", 1)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorMsg").value("用户不存在"));

        mockMvc.perform(delete("/api/users/{id}", missingId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorMsg").value("用户不存在"));

        mockMvc.perform(post("/api/users/{id}/reset-password", missingId)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetPasswordBody("t3-new-pass")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.errorMsg").value("用户不存在"));
    }

    @Test
    void resetPasswordForcesChangeOnNextLogin() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        String username = uniqueUsername("t3_reset");
        long id = createUser(token, username, "重置密码用户", "t3-reset-old", "user");
        // 新建账号本来就必须改密，这里消除该状态，验证重置接口确实是 mustChange 的来源
        userRepository.updatePassword(id, passwordEncoder.encode("t3-reset-old"), false);

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(username, "t3-reset-old")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.mustChangePassword").value(false));

        mockMvc.perform(post("/api/users/{id}/reset-password", id)
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(resetPasswordBody("t3-reset-new")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(username, "t3-reset-new")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.user.mustChangePassword").value(true));

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(username, "t3-reset-old")))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void listNormalizesPagingParams() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        // page=0 归 1，size=1000 限制为 100，接口不应报错
        mockMvc.perform(get("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "0")
                        .param("size", "1000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.total").isNumber());
    }

    private long createUser(String token, String username, String displayName,
                            String password, String role) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/users")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createUserBody(username, displayName, password, role)))
                .andExpect(status().isOk())
                .andReturn();
        return objectMapper.readTree(resultBody(result)).path("data").path("id").asLong();
    }

    private String loginAs(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginBody(username, password)))
                .andExpect(status().isOk())
                .andReturn();
        String token = objectMapper.readTree(resultBody(result)).path("data").path("token").asText();
        assertNotNull(token, "登录应返回 token");
        return token;
    }

    /**
     * 幂等重建测试账号：已存在则重置密码与资料，避免用例之间互相依赖执行顺序。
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

    private static String uniqueUsername(String prefix) {
        return prefix + "_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12)
                + "@inspur.com";
    }

    private String createUserBody(String username, String displayName,
                                  String password, String role) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("username", username);
        node.put("displayName", displayName);
        node.put("password", password);
        node.put("role", role);
        return objectMapper.writeValueAsString(node);
    }

    private String updateUserBody(String displayName, String role, Integer status) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("displayName", displayName);
        node.put("role", role);
        node.put("status", status);
        return objectMapper.writeValueAsString(node);
    }

    private String resetPasswordBody(String newPassword) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("newPassword", newPassword);
        return objectMapper.writeValueAsString(node);
    }

    private String loginBody(String username, String password) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("username", username);
        node.put("password", password);
        return objectMapper.writeValueAsString(node);
    }

    private static String resultBody(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }
}

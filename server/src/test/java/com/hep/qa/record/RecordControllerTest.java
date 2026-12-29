package com.hep.qa.record;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.hep.qa.common.DateTimes;
import com.hep.qa.user.UserEntity;
import com.hep.qa.user.UserRepository;
import org.junit.jupiter.api.BeforeEach;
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

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.LocalDateTime;

import static org.hamcrest.Matchers.matchesPattern;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 问答 / 登录记录查询接口集成测试（MockMvc + 共享 H2 test profile）。
 *
 * <p>本类用独立的 userId 插入固定数据，断言只针对这些数据，不受其他测试留下的记录影响。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class RecordControllerTest {

    private static final String ADMIN_USERNAME = "t3_rec_admin@inspur.com";

    private static final String ADMIN_PASSWORD = "t3-rec-admin-pass";

    private static final String NORMAL_USERNAME = "t3_rec_user@inspur.com";

    private static final String NORMAL_PASSWORD = "t3-rec-user-pass";

    /** 问答记录归属的测试用户 id（qa_record 无外键，可用固定虚拟 id 隔离数据） */
    private static final long QA_USER_ID = 900001L;

    private static final String QA_USERNAME = "t3_rec_owner@inspur.com";

    private static final long LOGIN_USER_ID = 900002L;

    private static final String LOGIN_USERNAME = "t3_rec_login@inspur.com";

    /** 用于验证「按姓名查询」的真实用户（需要 sys_user 中存在 display_name） */
    private static final String NAMED_USERNAME = "t3_rec_named@inspur.com";

    private static final String NAMED_DISPLAY_NAME = "T3记录姓名用户";

    private static final String KEYWORD = "T3RECUNIQUEKEY";

    private static final String CITATIONS_JSON = "{\"citations\":[{\"docId\":\"d1\",\"title\":\"语料A\"}]}";

    private static final String TIME_PATTERN = "\\d{4}-\\d{2}-\\d{2} \\d{2}:\\d{2}:\\d{2}";

    private static final String QA_OLDER_TIME = "2020-01-01 10:00:00";

    private static final String QA_NEWER_TIME = "2020-01-02 10:00:00";

    private static final String LOGIN_TIME = "2020-01-01 09:00:00";

    private static final String LOGIN_LATER_TIME = "2020-01-02 09:00:00";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private long qaOlderId;

    private long qaNewerId;

    @BeforeEach
    void setUpRecords() {
        ensureUser(ADMIN_USERNAME, "T3 记录管理员", ADMIN_PASSWORD, "admin", 1, false);
        ensureUser(NORMAL_USERNAME, "T3 记录普通用户", NORMAL_PASSWORD, "user", 1, false);
        ensureUser(NAMED_USERNAME, NAMED_DISPLAY_NAME, NORMAL_PASSWORD, "user", 1, false);

        jdbcTemplate.update("DELETE FROM qa_record WHERE user_id = ?", QA_USER_ID);
        jdbcTemplate.update("DELETE FROM login_record WHERE user_id = ?", LOGIN_USER_ID);

        long namedUserId = userRepository.findByUsername(NAMED_USERNAME).getId();
        long normalUserId = userRepository.findByUsername(NORMAL_USERNAME).getId();
        jdbcTemplate.update("DELETE FROM qa_record WHERE user_id = ?", namedUserId);
        jdbcTemplate.update("DELETE FROM qa_record WHERE user_id = ?", normalUserId);

        qaOlderId = insertQaRecord("旧问题 " + KEYWORD, "旧答案", QA_OLDER_TIME);
        qaNewerId = insertQaRecord("新问题 " + KEYWORD, "新答案", QA_NEWER_TIME);
        insertQaRecordFor(namedUserId, NAMED_USERNAME, "姓名查询问题 " + KEYWORD, "姓名查询答案", QA_NEWER_TIME);
        insertLoginRecord(true, LOGIN_TIME);
        insertLoginRecord(false, LOGIN_LATER_TIME);
    }

    @Test
    void qaRecordListReturnsNewestFirstWithoutCitations() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/qa-records")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "1")
                        .param("size", "10")
                        .param("userId", String.valueOf(QA_USER_ID))
                        .param("keyword", KEYWORD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list.length()").value(2))
                .andExpect(jsonPath("$.data.list[0].id").value((int) qaNewerId))
                .andExpect(jsonPath("$.data.list[0].question").value("新问题 " + KEYWORD))
                .andExpect(jsonPath("$.data.list[0].answer").value("新答案"))
                .andExpect(jsonPath("$.data.list[0].userId").value((int) QA_USER_ID))
                .andExpect(jsonPath("$.data.list[0].username").value(QA_USERNAME))
                .andExpect(jsonPath("$.data.list[0].sessionId").value("sess-1"))
                .andExpect(jsonPath("$.data.list[0].model").value("deepseek-chat"))
                .andExpect(jsonPath("$.data.list[0].status").value("success"))
                .andExpect(jsonPath("$.data.list[0].totalTokens").value(30))
                .andExpect(jsonPath("$.data.list[0].costMs").value(500))
                .andExpect(jsonPath("$.data.list[0].createdAt").value(QA_NEWER_TIME))
                .andExpect(jsonPath("$.data.list[0].createdAt").value(matchesPattern(TIME_PATTERN)))
                // 列表接口不返回引用原文
                .andExpect(jsonPath("$.data.list[0].citationsJson").doesNotExist())
                .andExpect(jsonPath("$.data.list[1].id").value((int) qaOlderId));

        // 分页：每页 1 条时第 2 页是较旧的一条
        mockMvc.perform(get("/api/qa-records")
                        .header("Authorization", "Bearer " + token)
                        .param("page", "2")
                        .param("size", "1")
                        .param("userId", String.valueOf(QA_USER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list.length()").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value((int) qaOlderId));
    }

    @Test
    void qaRecordListFiltersByTimeRange() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/qa-records")
                        .header("Authorization", "Bearer " + token)
                        .param("userId", String.valueOf(QA_USER_ID))
                        .param("from", "2020-01-02 00:00:00")
                        .param("to", "2020-01-02 23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list.length()").value(1))
                .andExpect(jsonPath("$.data.list[0].id").value((int) qaNewerId));
    }

    @Test
    void qaRecordDetailReturnsCitationsJson() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/qa-records/{id}", qaNewerId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.id").value((int) qaNewerId))
                .andExpect(jsonPath("$.data.question").value("新问题 " + KEYWORD))
                .andExpect(jsonPath("$.data.citationsJson").value(CITATIONS_JSON))
                .andExpect(jsonPath("$.data.promptTokens").value(10))
                .andExpect(jsonPath("$.data.completionTokens").value(20))
                .andExpect(jsonPath("$.data.finishedAt").value(matchesPattern(TIME_PATTERN)));
    }

    @Test
    void qaRecordDetailMissingReturns404() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/qa-records/{id}", 987654321L)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("记录不存在"));
    }

    @Test
    void loginRecordListFiltersBySuccess() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/login-records")
                        .header("Authorization", "Bearer " + token)
                        .param("userId", String.valueOf(LOGIN_USER_ID))
                        .param("success", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list.length()").value(1))
                .andExpect(jsonPath("$.data.list[0].username").value(LOGIN_USERNAME))
                .andExpect(jsonPath("$.data.list[0].success").value(true))
                .andExpect(jsonPath("$.data.list[0].ip").value("10.0.0.1"))
                .andExpect(jsonPath("$.data.list[0].loginAt").value(LOGIN_TIME))
                .andExpect(jsonPath("$.data.list[0].loginAt").value(matchesPattern(TIME_PATTERN)));

        mockMvc.perform(get("/api/login-records")
                        .header("Authorization", "Bearer " + token)
                        .param("userId", String.valueOf(LOGIN_USER_ID))
                        .param("success", "false"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].success").value(false))
                .andExpect(jsonPath("$.data.list[0].loginAt").value(LOGIN_LATER_TIME));

        // 不加 success 过滤时两条都在
        mockMvc.perform(get("/api/login-records")
                        .header("Authorization", "Bearer " + token)
                        .param("userId", String.valueOf(LOGIN_USER_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void loginRecordListFiltersByTimeRange() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/login-records")
                        .header("Authorization", "Bearer " + token)
                        .param("userId", String.valueOf(LOGIN_USER_ID))
                        .param("from", "2020-01-01 00:00:00")
                        .param("to", "2020-01-01 23:59:59"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].loginAt").value(LOGIN_TIME));
    }

    @Test
    void invalidTimeParameterReturns400() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/qa-records")
                        .header("Authorization", "Bearer " + token)
                        .param("from", "2020/01/01"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("时间格式不正确，应为 yyyy-MM-dd HH:mm:ss"));
    }

    @Test
    void normalUserForbiddenOnRecordEndpoints() throws Exception {
        String token = loginAs(NORMAL_USERNAME, NORMAL_PASSWORD);

        mockMvc.perform(get("/api/qa-records").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorMsg").value("无权限访问"));

        mockMvc.perform(get("/api/login-records").header("Authorization", "Bearer " + token))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorMsg").value("无权限访问"));
    }

    @Test
    void myHistoryReturnsOnlyCurrentUserRecordsWithCitations() throws Exception {
        long normalId = userRepository.findByUsername(NORMAL_USERNAME).getId();
        long ownId = insertQaRecordFor(normalId, NORMAL_USERNAME,
                "我的历史问题 " + KEYWORD, "我的历史答案", QA_NEWER_TIME);

        String token = loginAs(NORMAL_USERNAME, NORMAL_PASSWORD);
        mockMvc.perform(get("/api/chat/history")
                        .header("Authorization", "Bearer " + token)
                        .param("limit", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value((int) ownId))
                .andExpect(jsonPath("$.data[0].question").value("我的历史问题 " + KEYWORD))
                .andExpect(jsonPath("$.data[0].answer").value("我的历史答案"))
                .andExpect(jsonPath("$.data[0].citationsJson").value(CITATIONS_JSON))
                .andExpect(jsonPath("$.data[0].username").value(NORMAL_USERNAME));

        // 未登录不可访问
        mockMvc.perform(get("/api/chat/history"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void qaRecordListFiltersByUsernameOrDisplayName() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        // 按账号查询
        mockMvc.perform(get("/api/qa-records")
                        .header("Authorization", "Bearer " + token)
                        .param("user", QA_USERNAME))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2))
                .andExpect(jsonPath("$.data.list[0].username").value(QA_USERNAME));

        // 按姓名查询（sys_user.display_name）
        mockMvc.perform(get("/api/qa-records")
                        .header("Authorization", "Bearer " + token)
                        .param("user", NAMED_DISPLAY_NAME))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(1))
                .andExpect(jsonPath("$.data.list[0].username").value(NAMED_USERNAME));
    }

    @Test
    void loginRecordListFiltersByUserAccount() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        mockMvc.perform(get("/api/login-records")
                        .header("Authorization", "Bearer " + token)
                        .param("user", LOGIN_USERNAME))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.total").value(2));
    }

    @Test
    void userDeletesOwnConversationAndAdminSeesDeletedAudit() throws Exception {
        long normalId = userRepository.findByUsername(NORMAL_USERNAME).getId();
        String conversationId = "conv-" + KEYWORD + "-" + System.nanoTime();
        long firstId = insertQaRecordFor(normalId, NORMAL_USERNAME,
                "会话问题A " + KEYWORD, "回答A", QA_OLDER_TIME, conversationId);
        insertQaRecordFor(normalId, NORMAL_USERNAME,
                "会话问题B " + KEYWORD, "回答B", QA_NEWER_TIME, conversationId);
        String otherConversation = "conv-other-" + System.nanoTime();
        insertQaRecordFor(normalId, NORMAL_USERNAME,
                "其他会话问题 " + KEYWORD, "回答C", QA_NEWER_TIME, otherConversation);

        String token = loginAs(NORMAL_USERNAME, NORMAL_PASSWORD);
        mockMvc.perform(delete("/api/chat/history/{conversationId}", conversationId)
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(2));

        // 用户自己的历史不再包含已删除会话，其他会话仍在
        mockMvc.perform(get("/api/chat/history")
                        .header("Authorization", "Bearer " + token)
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].conversationId").value(otherConversation));

        // 管理员查看记录时仍能看到软删除记录及删除人/时间
        String adminToken = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        mockMvc.perform(get("/api/qa-records/{id}", firstId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(true))
                .andExpect(jsonPath("$.data.deletedByUsername").value(NORMAL_USERNAME))
                .andExpect(jsonPath("$.data.deletedAt").value(matchesPattern(TIME_PATTERN)));

        // 管理员记录接口只读，不提供删除能力
        mockMvc.perform(delete("/api/qa-records/{id}", firstId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().is4xxClientError());
    }

    @Test
    void userBatchDeletesOwnConversationsWithAudit() throws Exception {
        long normalId = userRepository.findByUsername(NORMAL_USERNAME).getId();
        String convA = "batch-A-" + System.nanoTime();
        String convB = "batch-B-" + System.nanoTime();
        String convC = "batch-C-" + System.nanoTime();
        String otherConv = "batch-other-" + System.nanoTime();
        long firstId = insertQaRecordFor(normalId, NORMAL_USERNAME,
                "批量会话A " + KEYWORD, "回答A", QA_OLDER_TIME, convA);
        insertQaRecordFor(normalId, NORMAL_USERNAME,
                "批量会话A二 " + KEYWORD, "回答A2", QA_NEWER_TIME, convA);
        insertQaRecordFor(normalId, NORMAL_USERNAME,
                "批量会话B " + KEYWORD, "回答B", QA_NEWER_TIME, convB);
        insertQaRecordFor(normalId, NORMAL_USERNAME,
                "批量删除保留会话 " + KEYWORD, "回答C", QA_OLDER_TIME, convC);
        insertQaRecordFor(QA_USER_ID, QA_USERNAME,
                "别人的会话 " + KEYWORD, "回答D", QA_NEWER_TIME, otherConv);

        String token = loginAs(NORMAL_USERNAME, NORMAL_PASSWORD);
        ObjectNode body = objectMapper.createObjectNode();
        body.putArray("conversationIds").add(convA).add(convB).add(otherConv);
        mockMvc.perform(post("/api/chat/history/batch-delete")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(body)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").value(3));

        // 剩余未删除的会话只有 convC；别人的会话不受影响
        mockMvc.perform(get("/api/chat/history")
                        .header("Authorization", "Bearer " + token)
                        .param("limit", "50"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].conversationId").value(convC));

        // 跨设备清缓存所需的已删除会话 id
        mockMvc.perform(get("/api/chat/history/deleted")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));

        // 管理员仍可看到软删除记录和删除审计
        String adminToken = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        mockMvc.perform(get("/api/qa-records/{id}", firstId)
                        .header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.deleted").value(true))
                .andExpect(jsonPath("$.data.deletedByUsername").value(NORMAL_USERNAME))
                .andExpect(jsonPath("$.data.deletedAt").value(matchesPattern(TIME_PATTERN)));

        // 空列表返回 400
        ObjectNode empty = objectMapper.createObjectNode();
        empty.putArray("conversationIds");
        mockMvc.perform(post("/api/chat/history/batch-delete")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(empty)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("请选择要删除的历史会话"));
    }

    private long insertQaRecord(String question, String answer, String createdAt) {
        return insertQaRecordFor(QA_USER_ID, QA_USERNAME, question, answer, createdAt);
    }

    private long insertQaRecordFor(long userId, String username, String question, String answer,
                                   String createdAt) {
        String conversationId = "conv-" + userId + "-" + Math.abs((userId + "-" + question).hashCode());
        return insertQaRecordFor(userId, username, question, answer, createdAt, conversationId);
    }

    private long insertQaRecordFor(long userId, String username, String question, String answer,
                                   String createdAt, String conversationId) {
        LocalDateTime created = LocalDateTime.parse(createdAt, DateTimes.FORMATTER);
        jdbcTemplate.update(
                "INSERT INTO qa_record (user_id, username, conversation_id, session_id, server_session_id, question, "
                        + "answer, citations_json, model, prompt_tokens, completion_tokens, total_tokens, "
                        + "first_token_rt, tokens_per_sec, cost_ms, status, error_msg, created_at, finished_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)",
                userId, username, conversationId, "sess-1", "server-1", question,
                answer, CITATIONS_JSON, "deepseek-chat", 10, 20, 30,
                100, new BigDecimal("12.34"), 500, "success", null,
                Timestamp.valueOf(created), Timestamp.valueOf(created.plusSeconds(5)));
        Long id = jdbcTemplate.queryForObject(
                "SELECT id FROM qa_record WHERE user_id = ? AND question = ?",
                Long.class, userId, question);
        if (id == null) {
            throw new IllegalStateException("插入 qa_record 后未查询到主键");
        }
        return id.longValue();
    }

    private void insertLoginRecord(boolean success, String loginAt) {
        jdbcTemplate.update(
                "INSERT INTO login_record (user_id, username, success, ip, user_agent, message, login_at) "
                        + "VALUES (?, ?, ?, ?, ?, ?, ?)",
                LOGIN_USER_ID, LOGIN_USERNAME, success ? 1 : 0, "10.0.0.1", "JUnit",
                success ? "登录成功" : "密码错误",
                Timestamp.valueOf(LocalDateTime.parse(loginAt, DateTimes.FORMATTER)));
    }

    private String loginAs(String username, String password) throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("username", username);
        node.put("password", password);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(node)))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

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
}

package com.hep.qa.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.hep.qa.user.UserEntity;
import com.hep.qa.user.UserRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 问答代理集成测试：本地 HttpServer 模拟 SFM SSE，验证流式透传与落库。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChatProxyTest {

    private static final String USERNAME = "t4_chat_user@inspur.com";

    private static final String PASSWORD = "t4-chat-pass";

    private static final String QUESTION = "请介绍高教社语料库";

    private static final String CHAT_PATH =
            "/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/opentrek-chat/v2/completions";

    private static final String SSE_RESPONSE =
            "data: {\"id\":\"srv-sess-1\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"role\":\"assistant\",\"type\":\"progress\",\"content\":\"\","
                    + "\"features\":{\"progress\":\"正在检索语料\"}}}\n\n"
                    + "data: {\"id\":\"srv-sess-1\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"role\":\"assistant\",\"type\":\"text\",\"content\":\"你好\"}}\n\n"
                    + "data: {\"id\":\"srv-sess-1\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"role\":\"assistant\",\"type\":\"text\",\"content\":\"世界\"}}\n\n"
                    + "data: {\"id\":\"srv-sess-1\",\"status_code\":\"SUCCESS\",\"finish\":true,"
                    + "\"message\":{\"role\":\"assistant\",\"type\":\"statistics\",\"content\":\"\","
                    + "\"features\":{\"model\":\"mock-model\",\"prompt_tokens\":10,"
                    + "\"completion_tokens\":2,\"total_tokens\":12,\"first_token_rt\":30,"
                    + "\"tokens_per_sec\":20.5,\"response_time\":120}}}\n\n"
                    + "data: [DONE]\n\n";

    /** 无 finish=true 的流：模拟 SFM 异常 EOF，用于验证不会误记 success */
    private static final String EOF_RESPONSE =
            "data: {\"id\":\"srv-eof\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"type\":\"progress\",\"content\":\"\","
                    + "\"features\":{\"progress\":\"检索中\"}}}\n\n"
                    + "data: {\"id\":\"srv-eof\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"type\":\"text\",\"content\":\"你好\"}}\n\n"
                    + "data: {\"id\":\"srv-eof\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"type\":\"text\",\"content\":\"世界\"}}\n\n"
                    + "data: {\"id\":\"srv-eof\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"type\":\"doc_citations\",\"content\":\"\","
                    + "\"features\":{\"doc_citations\":[{\"metadata\":{\"title\":\"语料B\"}}]}}}\n\n"
                    + "data: {\"id\":\"srv-eof\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"type\":\"statistics\",\"content\":\"\","
                    + "\"features\":{\"model\":\"eof-model\",\"prompt_tokens\":8,"
                    + "\"completion_tokens\":2,\"total_tokens\":10,\"first_token_rt\":25,"
                    + "\"tokens_per_sec\":10.5}}}\n\n";

    private static final AtomicReference<String> LAST_AUTH = new AtomicReference<String>();

    private static final AtomicReference<String> LAST_APP_CODE = new AtomicReference<String>();

    private static final AtomicReference<String> LAST_BODY = new AtomicReference<String>();

    private static final AtomicReference<String> LAST_SESSION_HEADER =
            new AtomicReference<String>();

    private static final HttpServer MOCK_SFM;

    static {
        try {
            MOCK_SFM = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            MOCK_SFM.createContext(CHAT_PATH, new ChatSseHandler());
            MOCK_SFM.setExecutor(Executors.newCachedThreadPool(new ThreadFactory() {
                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "mock-sfm-chat");
                    thread.setDaemon(true);
                    return thread;
                }
            }));
            MOCK_SFM.start();
        } catch (IOException ex) {
            throw new ExceptionInInitializerError(ex);
        }
    }

    @DynamicPropertySource
    static void sfmProperties(DynamicPropertyRegistry registry) {
        registry.add("app.sfm.base-url",
                () -> "http://127.0.0.1:" + MOCK_SFM.getAddress().getPort());
        registry.add("app.sfm.app-key", () -> "test-key");
        registry.add("app.sfm.app-code", () -> "test-code");
    }

    @AfterAll
    static void stopMockServer() {
        MOCK_SFM.stop(0);
    }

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

    @BeforeEach
    void ensureUser() {
        UserEntity existing = userRepository.findByUsername(USERNAME);
        if (existing == null) {
            UserEntity user = new UserEntity();
            user.setUsername(USERNAME);
            user.setDisplayName("T4 问答用户");
            user.setPasswordHash(passwordEncoder.encode(PASSWORD));
            user.setRoleCode("user");
            user.setStatus(1);
            user.setMustChangePassword(false);
            userRepository.insert(user);
            return;
        }
        userRepository.updatePassword(existing.getId(), passwordEncoder.encode(PASSWORD), false);
        userRepository.updateProfile(existing.getId(), "T4 问答用户", "user", 1);
    }

    @Test
    void streamsSseFromSfmAndPersistsSuccessfulRecord() throws Exception {
        String token = loginAs(USERNAME, PASSWORD);
        String localSessionId = "chat-test-" + UUID.randomUUID();
        String conversationId = "conv-test-" + UUID.randomUUID();

        String sse = streamChat(token, localSessionId, chatBody(QUESTION, "user"), conversationId);

        assertTrue(sse.contains("progress"), "SSE 应原样包含 progress 事件，实际响应对：" + sse);
        assertTrue(sse.contains("data:"), "SSE 响应应保留 data: 帧前缀，实际响应对：" + sse);
        assertTrue(sse.contains("你好") && sse.contains("世界"),
                "SSE 应包含 text 增量，实际响应对：" + sse);
        assertTrue(sse.contains("statistics"), "SSE 应包含 statistics 事件，实际响应对：" + sse);

        assertEquals("Bearer test-key", LAST_AUTH.get(), "应注入 SFM app-key");
        assertEquals("test-code", LAST_APP_CODE.get(), "应透传 appCode");
        assertEquals(localSessionId, LAST_SESSION_HEADER.get(), "应把 x-session-id 转发给 SFM");
        assertNotNull(LAST_BODY.get(), "mock SFM 应收到请求体");
        assertTrue(LAST_BODY.get().contains(QUESTION), "请求体应包含用户问题，实际：" + LAST_BODY.get());
        assertTrue(LAST_BODY.get().contains("\"stream\":true"), "请求体应要求流式，实际：" + LAST_BODY.get());

        Map<String, Object> record = awaitFinishedRecord(localSessionId);
        assertEquals("success", record.get("status"));
        assertEquals(QUESTION, record.get("question"));
        assertEquals("你好世界", record.get("answer"));
        assertEquals("srv-sess-1", record.get("server_session_id"));
        assertEquals(conversationId, record.get("conversation_id"));
        assertEquals("mock-model", record.get("model"));
        assertEquals(12, ((Number) record.get("total_tokens")).intValue());
        assertEquals(30, ((Number) record.get("first_token_rt")).intValue());
        assertNotNull(record.get("cost_ms"));
    }

    @Test
    void bodySessionIdTakesPriorityOverHeader() throws Exception {
        String token = loginAs(USERNAME, PASSWORD);
        String bodySessionId = "body-session-" + UUID.randomUUID();
        String headerSessionId = "header-session-" + UUID.randomUUID();

        String sse = streamChat(token, headerSessionId,
                chatBody(QUESTION, "user", bodySessionId));

        assertTrue(sse.contains("data:"));
        assertEquals(bodySessionId, LAST_SESSION_HEADER.get(), "body session_id 应优先转发给 SFM");
        assertFalse(LAST_BODY.get().contains("session_id"),
                "session_id 只通过请求头转发，不应出现在 SFM 请求体中：" + LAST_BODY.get());

        Map<String, Object> record = awaitFinishedRecord(bodySessionId);
        assertEquals("success", record.get("status"));
        Integer headerCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM qa_record WHERE session_id = ?",
                Integer.class, headerSessionId);
        assertEquals(Integer.valueOf(0), headerCount, "header 会话 id 不应覆盖 body 值");
    }

    @Test
    void eofWithoutFinishMarksErrorAndKeepsPartialData() throws Exception {
        String token = loginAs(USERNAME, PASSWORD);
        String localSessionId = "chat-eof-" + UUID.randomUUID();

        String sse = streamChat(token, localSessionId, chatBody("强制提前结束 force_eof", "user"));
        assertTrue(sse.contains("data:"));

        Map<String, Object> record = awaitFinishedRecord(localSessionId);
        assertEquals("error", record.get("status"), "无 finish 的 EOF 不能记为 success");
        assertEquals("SFM 流意外结束", record.get("error_msg"));
        assertEquals("你好世界", record.get("answer"), "错误状态也应保留已累积答案");
        assertEquals("srv-eof", record.get("server_session_id"));
        assertNotNull(record.get("citations_json"), "失败时也应保留已解析引用");
        assertTrue(String.valueOf(record.get("citations_json")).contains("语料B"));
        assertEquals("eof-model", record.get("model"), "失败时也应保留统计");
        assertEquals(10, ((Number) record.get("total_tokens")).intValue());
    }

    @Test
    void chatWithoutTokenReturns401() throws Exception {
        mockMvc.perform(post("/api/chat/completions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatBody(QUESTION, "user")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    void lastMessageMustBeUser() throws Exception {
        String token = loginAs(USERNAME, PASSWORD);

        mockMvc.perform(post("/api/chat/completions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatBody(QUESTION, "assistant")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("最后一条消息必须是用户提问"));
    }

    @Test
    void blankQuestionReturns400() throws Exception {
        String token = loginAs(USERNAME, PASSWORD);

        mockMvc.perform(post("/api/chat/completions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatBody("   ", "user")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.errorMsg").value("提问内容不能为空"));
    }

    private Map<String, Object> awaitFinishedRecord(String sessionId) throws InterruptedException {
        long deadline = System.currentTimeMillis() + 5000L;
        Map<String, Object> latest = Collections.emptyMap();
        while (System.currentTimeMillis() < deadline) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT status, question, answer, conversation_id, server_session_id, model, total_tokens, "
                            + "first_token_rt, cost_ms, citations_json, error_msg "
                            + "FROM qa_record WHERE session_id = ?",
                    sessionId);
            if (!rows.isEmpty()) {
                latest = rows.get(0);
                String status = String.valueOf(latest.get("status"));
                if ("success".equals(status) || "error".equals(status) || "stopped".equals(status)) {
                    return latest;
                }
            }
            Thread.sleep(50L);
        }
        fail("qa_record 未在 5 秒内结束，sessionId=" + sessionId + "，最后状态=" + latest);
        return latest;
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

    /**
     * 发起流式问答并等待异步响应写完，返回 SSE 原文。
     */
    private String streamChat(String token, String headerSessionId, String body) throws Exception {
        return streamChat(token, headerSessionId, body, null);
    }

    private String streamChat(String token, String headerSessionId, String body,
                              String conversationId) throws Exception {
        MockHttpServletRequestBuilder builder = post("/api/chat/completions")
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
        if (headerSessionId != null) {
            builder.header("x-session-id", headerSessionId);
        }
        if (conversationId != null) {
            builder.header("x-conversation-id", conversationId);
        }
        MvcResult pending = mockMvc.perform(builder)
                .andExpect(request().asyncStarted())
                .andReturn();
        // MockMvc 的 asyncDispatch 不等待异步结果，这里显式等待后台线程写完 SSE
        pending.getAsyncResult(10_000L);
        MvcResult result = mockMvc.perform(asyncDispatch(pending))
                .andExpect(status().isOk())
                .andReturn();
        return result.getResponse().getContentAsString(StandardCharsets.UTF_8);
    }

    private String chatBody(String content, String role) throws Exception {
        return chatBody(content, role, null);
    }

    private String chatBody(String content, String role, String sessionId) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode messages = root.putArray("messages");
        ObjectNode message = messages.addObject();
        message.put("role", role);
        message.put("content", content);
        root.put("stream", true);
        if (sessionId != null) {
            root.put("session_id", sessionId);
        }
        return objectMapper.writeValueAsString(root);
    }

    private static final class ChatSseHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            LAST_AUTH.set(exchange.getRequestHeaders().getFirst("Authorization"));
            LAST_APP_CODE.set(exchange.getRequestHeaders().getFirst("appCode"));
            LAST_SESSION_HEADER.set(exchange.getRequestHeaders().getFirst("x-session-id"));
            String requestBody = readBody(exchange.getRequestBody());
            LAST_BODY.set(requestBody);

            boolean forceEof = requestBody != null && requestBody.contains("force_eof");
            byte[] response = (forceEof ? EOF_RESPONSE : SSE_RESPONSE)
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=UTF-8");
            exchange.sendResponseHeaders(200, response.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(response);
                output.flush();
            }
        }

        private static String readBody(InputStream input) throws IOException {
            try (InputStream stream = input) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[1024];
                int read;
                while ((read = stream.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
                return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
            }
        }
    }
}

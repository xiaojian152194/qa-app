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

    private static final AtomicReference<String> LAST_AUTH = new AtomicReference<String>();

    private static final AtomicReference<String> LAST_APP_CODE = new AtomicReference<String>();

    private static final AtomicReference<String> LAST_BODY = new AtomicReference<String>();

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

        MvcResult pending = mockMvc.perform(post("/api/chat/completions")
                        .header("Authorization", "Bearer " + token)
                        .header("x-session-id", localSessionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatBody(QUESTION, "user")))
                .andExpect(request().asyncStarted())
                .andReturn();

        // MockMvc 的 asyncDispatch 不等待异步结果，这里显式等待后台线程写完 SSE
        pending.getAsyncResult(10_000L);

        MvcResult result = mockMvc.perform(asyncDispatch(pending))
                .andExpect(status().isOk())
                .andReturn();

        String sse = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(sse.contains("progress"), "SSE 应原样包含 progress 事件，实际响应对：" + sse);
        assertTrue(sse.contains("你好") && sse.contains("世界"),
                "SSE 应包含 text 增量，实际响应对：" + sse);
        assertTrue(sse.contains("statistics"), "SSE 应包含 statistics 事件，实际响应对：" + sse);

        assertEquals("Bearer test-key", LAST_AUTH.get(), "应注入 SFM app-key");
        assertEquals("test-code", LAST_APP_CODE.get(), "应透传 appCode");
        assertNotNull(LAST_BODY.get(), "mock SFM 应收到请求体");
        assertTrue(LAST_BODY.get().contains(QUESTION), "请求体应包含用户问题，实际：" + LAST_BODY.get());
        assertTrue(LAST_BODY.get().contains("\"stream\":true"), "请求体应要求流式，实际：" + LAST_BODY.get());

        Map<String, Object> record = awaitFinishedRecord(localSessionId);
        assertEquals("success", record.get("status"));
        assertEquals(QUESTION, record.get("question"));
        assertEquals("你好世界", record.get("answer"));
        assertEquals("srv-sess-1", record.get("server_session_id"));
        assertEquals("mock-model", record.get("model"));
        assertEquals(12, ((Number) record.get("total_tokens")).intValue());
        assertEquals(30, ((Number) record.get("first_token_rt")).intValue());
        assertNotNull(record.get("cost_ms"));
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
                    "SELECT status, question, answer, server_session_id, model, total_tokens, "
                            + "first_token_rt, cost_ms FROM qa_record WHERE session_id = ?",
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

    private String chatBody(String content, String role) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode messages = root.putArray("messages");
        ObjectNode message = messages.addObject();
        message.put("role", role);
        message.put("content", content);
        root.put("stream", true);
        return objectMapper.writeValueAsString(root);
    }

    private static final class ChatSseHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            LAST_AUTH.set(exchange.getRequestHeaders().getFirst("Authorization"));
            LAST_APP_CODE.set(exchange.getRequestHeaders().getFirst("appCode"));
            LAST_BODY.set(readBody(exchange.getRequestBody()));

            byte[] response = SSE_RESPONSE.getBytes(StandardCharsets.UTF_8);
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

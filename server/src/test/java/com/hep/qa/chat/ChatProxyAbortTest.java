package com.hep.qa.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.hep.qa.config.SfmProperties;
import com.hep.qa.user.UserEntity;
import com.hep.qa.user.UserRepository;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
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
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 客户端主动断连路径：abort 必须非阻塞，worker 必须收敛，记录必须落 stopped。
 *
 * <p>mock SFM 只发一帧后保持连接不出帧，配合 1s 读超时复现 JDK8
 * {@code ChunkedInputStream} read/close 互斥导致 disconnect 阻塞的场景。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(ChatProxyAbortTest.CapturingConfig.class)
class ChatProxyAbortTest {

    private static final String USERNAME = "t4_chat_abort@inspur.com";

    private static final String PASSWORD = "t4-chat-abort-pass";

    private static final String CHAT_PATH =
            "/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/opentrek-chat/v2/completions";

    private static final String FIRST_FRAME =
            "data: {\"id\":\"srv-slow\",\"status_code\":\"SUCCESS\",\"finish\":false,"
                    + "\"message\":{\"type\":\"text\",\"content\":\"首帧\"}}\n\n";

    private static final CountDownLatch FIRST_FRAME_SENT = new CountDownLatch(1);

    private static final CountDownLatch FIRST_FRAME_CONSUMED = new CountDownLatch(1);

    private static final HttpServer MOCK_SFM;

    static {
        try {
            MOCK_SFM = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            MOCK_SFM.createContext(CHAT_PATH, new SlowSseHandler());
            MOCK_SFM.setExecutor(Executors.newCachedThreadPool(new ThreadFactory() {
                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "mock-sfm-slow");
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
        // 读超时收敛到 1s，验证 abort 后 worker 不会挂 300s
        registry.add("app.chat.read-timeout-seconds", () -> "1");
    }

    @AfterAll
    static void stopMockServer() {
        MOCK_SFM.stop(0);
    }

    @TestConfiguration
    static class CapturingConfig {

        @Bean
        @Primary
        CapturingSfmClient capturingSfmClient(SfmProperties properties,
                                              @Value("${app.chat.read-timeout-seconds:30}")
                                                      int readTimeoutSeconds) {
            return new CapturingSfmClient(properties, readTimeoutSeconds);
        }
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

    @Autowired
    private CapturingSfmClient capturingSfmClient;

    @BeforeEach
    void ensureUser() {
        UserEntity existing = userRepository.findByUsername(USERNAME);
        if (existing == null) {
            UserEntity user = new UserEntity();
            user.setUsername(USERNAME);
            user.setDisplayName("T4 断连测试用户");
            user.setPasswordHash(passwordEncoder.encode(PASSWORD));
            user.setRoleCode("user");
            user.setStatus(1);
            user.setMustChangePassword(false);
            userRepository.insert(user);
            return;
        }
        userRepository.updatePassword(existing.getId(), passwordEncoder.encode(PASSWORD), false);
        userRepository.updateProfile(existing.getId(), "T4 断连测试用户", "user", 1);
    }

    @Test
    void abortReturnsImmediatelyAndStopsRecordAndWorker() throws Exception {
        String token = loginAs();
        String sessionId = "abort-" + UUID.randomUUID();

        MvcResult pending = mockMvc.perform(post("/api/chat/completions")
                        .header("Authorization", "Bearer " + token)
                        .header("x-session-id", sessionId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatBody("slow_stream " + sessionId)))
                .andExpect(request().asyncStarted())
                .andReturn();

        assertTrue(FIRST_FRAME_SENT.await(5, TimeUnit.SECONDS), "mock SFM 应已发出首帧");
        assertTrue(FIRST_FRAME_CONSUMED.await(5, TimeUnit.SECONDS), "worker 应已消费首帧并进入下一次阻塞读");
        // 首帧消费后 worker 已切到下一次 readLine，确保 abort 时确实处于阻塞读状态
        Thread.sleep(100L);
        SfmClient.StreamControl control = capturingSfmClient.awaitControl(5000L);
        assertNotNull(control, "应能拿到后台流的 StreamControl");

        long abortAt = System.currentTimeMillis();
        control.abort();
        long abortCost = System.currentTimeMillis() - abortAt;
        assertTrue(abortCost < 100,
                "abort 不得被底层 disconnect 阻塞，实际耗时 " + abortCost + "ms");

        Map<String, Object> record = awaitStatus(sessionId, "stopped", 5000L);
        assertEquals("stopped", record.get("status"));
        assertEquals("客户端断开", record.get("error_msg"));

        assertTrue(capturingSfmClient.awaitFinished(3000L),
                "abort 后 worker 应在 read-timeout+2s 内结束");
        long workerCost = capturingSfmClient.getFinishedAtMillis() - abortAt;
        assertTrue(workerCost <= 3000L,
                "abort 后 worker 结束耗时 " + workerCost + "ms，超过 read-timeout+2s");

        // 等异步请求收尾，避免线程/上下文残留
        pending.getAsyncResult(5000L);
    }

    private Map<String, Object> awaitStatus(String sessionId, String expectedStatus, long timeoutMs)
            throws InterruptedException {
        long deadline = System.currentTimeMillis() + timeoutMs;
        Map<String, Object> latest = Collections.emptyMap();
        while (System.currentTimeMillis() < deadline) {
            List<Map<String, Object>> rows = jdbcTemplate.queryForList(
                    "SELECT status, error_msg, answer FROM qa_record WHERE session_id = ?",
                    sessionId);
            if (!rows.isEmpty()) {
                latest = rows.get(0);
                if (expectedStatus.equals(String.valueOf(latest.get("status")))) {
                    return latest;
                }
            }
            Thread.sleep(50L);
        }
        throw new AssertionError("qa_record 未在 " + timeoutMs + "ms 内变为 " + expectedStatus
                + "，sessionId=" + sessionId + "，最后状态=" + latest);
    }

    private String loginAs() throws Exception {
        ObjectNode node = objectMapper.createObjectNode();
        node.put("username", USERNAME);
        node.put("password", PASSWORD);
        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(node)))
                .andExpect(status().isOk())
                .andReturn();
        String body = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return objectMapper.readTree(body).path("data").path("token").asText();
    }

    private String chatBody(String content) throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode messages = root.putArray("messages");
        ObjectNode message = messages.addObject();
        message.put("role", "user");
        message.put("content", content);
        root.put("stream", true);
        return objectMapper.writeValueAsString(root);
    }

    /**
     * 捕获控制器创建的 StreamControl，并统计 worker 结束时间。
     */
    static class CapturingSfmClient extends SfmClient {

        private final AtomicReference<StreamControl> lastControl =
                new AtomicReference<StreamControl>();

        private final CountDownLatch finished = new CountDownLatch(1);

        private volatile long finishedAtMillis;

        CapturingSfmClient(SfmProperties properties, int readTimeoutSeconds) {
            super(properties, readTimeoutSeconds);
        }

        @Override
        public void streamChat(String requestJson, String sessionId, StreamControl control,
                               DataHandler handler) {
            lastControl.set(control);
            DataHandler countingHandler = json -> {
                try {
                    return handler.onData(json);
                } finally {
                    // 用于确认 worker 已消费首帧、随后进入阻塞读
                    FIRST_FRAME_CONSUMED.countDown();
                }
            };
            try {
                super.streamChat(requestJson, sessionId, control, countingHandler);
            } finally {
                finishedAtMillis = System.currentTimeMillis();
                finished.countDown();
            }
        }

        StreamControl awaitControl(long timeoutMs) throws InterruptedException {
            long deadline = System.currentTimeMillis() + timeoutMs;
            while (System.currentTimeMillis() < deadline) {
                StreamControl control = lastControl.get();
                if (control != null) {
                    return control;
                }
                Thread.sleep(20L);
            }
            return lastControl.get();
        }

        boolean awaitFinished(long timeoutMs) throws InterruptedException {
            return finished.await(timeoutMs, TimeUnit.MILLISECONDS);
        }

        long getFinishedAtMillis() {
            return finishedAtMillis;
        }
    }

    private static final class SlowSseHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            drain(exchange.getRequestBody());
            byte[] response = FIRST_FRAME.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "text/event-stream; charset=UTF-8");
            // 0 表示 chunked：先发一帧，然后保持连接不再出帧
            exchange.sendResponseHeaders(200, 0);
            OutputStream output = exchange.getResponseBody();
            output.write(response);
            output.flush();
            FIRST_FRAME_SENT.countDown();
            try {
                Thread.sleep(10_000L);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
            }
            try {
                output.close();
            } catch (IOException ignored) {
                // 客户端已断开时关闭失败是预期行为
            }
        }

        private static void drain(InputStream input) throws IOException {
            try (InputStream stream = input) {
                ByteArrayOutputStream buffer = new ByteArrayOutputStream();
                byte[] chunk = new byte[1024];
                int read;
                while ((read = stream.read(chunk)) != -1) {
                    buffer.write(chunk, 0, read);
                }
            }
        }
    }
}

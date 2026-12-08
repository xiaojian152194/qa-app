package com.hep.qa.kb;

import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 知识库代理集成测试：本地 HttpServer 模拟 SFM，验证鉴权、请求头注入与状态透传。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class KbProxyTest {

    private static final String ADMIN_USERNAME = "t4_kb_admin@inspur.com";

    private static final String ADMIN_PASSWORD = "t4-kb-admin-pass";

    private static final String NORMAL_USERNAME = "t4_kb_user@inspur.com";

    private static final String NORMAL_PASSWORD = "t4-kb-user-pass";

    private static final String KB_LIST_PATH =
            "/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/kortex/api/kb/list";

    private static final String SUCCESS_BODY =
            "{\"success\":true,\"data\":{\"total\":1,\"list\":[{\"id\":\"kb-1\",\"name\":\"语料库\"}]}}";

    private static final String ERROR_BODY =
            "{\"success\":false,\"errorMsg\":\"workspacecode 不匹配\"}";

    private static final AtomicReference<String> LAST_AUTH = new AtomicReference<String>();

    private static final AtomicReference<String> LAST_WORKSPACE = new AtomicReference<String>();

    private static final AtomicReference<String> LAST_BODY = new AtomicReference<String>();

    private static final HttpServer MOCK_SFM;

    static {
        try {
            MOCK_SFM = HttpServer.create(
                    new InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0), 0);
            MOCK_SFM.createContext(KB_LIST_PATH, new KbMockHandler());
            MOCK_SFM.setExecutor(Executors.newCachedThreadPool(new ThreadFactory() {
                @Override
                public Thread newThread(Runnable runnable) {
                    Thread thread = new Thread(runnable, "mock-sfm-kb");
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
        registry.add("app.sfm.workspace-code", () -> "test-workspace");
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
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void ensureUsers() {
        ensureUser(ADMIN_USERNAME, "T4 知识库管理员", ADMIN_PASSWORD, "admin");
        ensureUser(NORMAL_USERNAME, "T4 知识库普通用户", NORMAL_PASSWORD, "user");
    }

    @Test
    void adminCanProxyKbListAndBodyIsPassedThrough() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);
        String requestBody = "{\"page\":1,\"size\":10}";

        MvcResult result = mockMvc.perform(post("/api/kb/list")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(responseBody.contains("kb-1"), "应透传网关响应体，实际：" + responseBody);
        assertEquals("Bearer test-key", LAST_AUTH.get(), "应注入 SFM app-key");
        assertEquals("test-workspace", LAST_WORKSPACE.get(), "应注入 workspacecode");
        assertEquals(requestBody, LAST_BODY.get(), "应原样透传请求体");
    }

    @Test
    void nonAdminGets403() throws Exception {
        String token = loginAs(NORMAL_USERNAME, NORMAL_PASSWORD);

        mockMvc.perform(post("/api/kb/list")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"page\":1,\"size\":10}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.errorMsg").value("无权限访问"));
    }

    @Test
    void upstreamErrorStatusAndBodyArePassedThrough() throws Exception {
        String token = loginAs(ADMIN_USERNAME, ADMIN_PASSWORD);

        MvcResult result = mockMvc.perform(post("/api/kb/list")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"force_error\":true}"))
                .andExpect(status().isForbidden())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        assertTrue(responseBody.contains("workspacecode 不匹配"), "应透传网关错误 JSON，实际：" + responseBody);
    }

    private void ensureUser(String username, String displayName, String rawPassword, String role) {
        UserEntity existing = userRepository.findByUsername(username);
        if (existing == null) {
            UserEntity user = new UserEntity();
            user.setUsername(username);
            user.setDisplayName(displayName);
            user.setPasswordHash(passwordEncoder.encode(rawPassword));
            user.setRoleCode(role);
            user.setStatus(1);
            user.setMustChangePassword(false);
            userRepository.insert(user);
            return;
        }
        userRepository.updatePassword(existing.getId(), passwordEncoder.encode(rawPassword), false);
        userRepository.updateProfile(existing.getId(), displayName, role, 1);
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

    private static final class KbMockHandler implements HttpHandler {

        @Override
        public void handle(HttpExchange exchange) throws IOException {
            LAST_AUTH.set(exchange.getRequestHeaders().getFirst("Authorization"));
            LAST_WORKSPACE.set(exchange.getRequestHeaders().getFirst("x-sfm-workspacecode"));
            String body = readBody(exchange.getRequestBody());
            LAST_BODY.set(body);

            boolean forceError = body != null && body.contains("force_error");
            byte[] response = (forceError ? ERROR_BODY : SUCCESS_BODY).getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=UTF-8");
            exchange.sendResponseHeaders(forceError ? 403 : 200, response.length);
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

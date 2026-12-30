package com.hep.qa.auth;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hep.qa.config.OAuthProperties;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * OAuthService 协议解析与 HTTP 调用单元测试（本地 mock 统一认证服务）。
 */
class OAuthServiceTest {

    private HttpServer server;

    private final AtomicReference<String> tokenMethod = new AtomicReference<String>();

    private final AtomicReference<String> tokenQuery = new AtomicReference<String>();

    private final AtomicReference<String> profileMethod = new AtomicReference<String>();

    private final AtomicReference<String> profileQuery = new AtomicReference<String>();

    @BeforeEach
    void setUp() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/cas/oauth2.0/accessToken", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                tokenMethod.set(exchange.getRequestMethod());
                tokenQuery.set(exchange.getRequestURI().getRawQuery());
                byte[] body = "{\"access_token\":\"test-access-token\",\"token_type\":\"bearer\"}"
                        .getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json;charset=UTF-8");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            }
        });
        server.createContext("/cas/oauth2.0/profile", new HttpHandler() {
            @Override
            public void handle(HttpExchange exchange) throws IOException {
                profileMethod.set(exchange.getRequestMethod());
                profileQuery.set(exchange.getRequestURI().getRawQuery());
                String json = "{\"id\":\"T241801003\",\"attributes\":["
                        + "{\"CODE\":\"T241801003\"},{\"XM\":\"测试用户\"},{\"DWH\":\"D01\"},"
                        + "{\"DWMC\":\"测试学院\"},{\"YHLX\":\"1\"},{\"ZJHM\":\"encrypted\"}]}";
                byte[] body = json.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json;charset=UTF-8");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            }
        });
        server.start();
    }

    @AfterEach
    void tearDown() {
        if (server != null) {
            server.stop(0);
        }
    }

    private OAuthProperties properties() {
        int port = server.getAddress().getPort();
        OAuthProperties properties = new OAuthProperties();
        properties.setAppId("test-app-id");
        properties.setAppSecret("test-app-secret");
        properties.setAuthorizeUrl("http://127.0.0.1:" + port + "/cas/oauth2.0/authorize");
        properties.setTokenUrl("http://127.0.0.1:" + port + "/cas/oauth2.0/accessToken");
        properties.setProfileUrl("http://127.0.0.1:" + port + "/cas/oauth2.0/profile");
        properties.setCallbackUrl("http://117.73.22.90:8999/api/auth/oauth/callback");
        return properties;
    }

    @Test
    void fetchProfileUsesPutTokenAndGetProfileWithAccessToken() {
        OAuthService service = new OAuthService(properties(), new ObjectMapper());
        OAuthProfile profile = service.fetchProfile("code-123");

        assertEquals("PUT", tokenMethod.get(), "按 Demo 的 springSecurityCompliant 模式，accessToken 使用 PUT");
        assertNotNull(tokenQuery.get());
        assertTrue(tokenQuery.get().contains("client_id=test-app-id"));
        assertTrue(tokenQuery.get().contains("code=code-123"));
        assertTrue(tokenQuery.get().contains("redirect_uri="));
        assertEquals("GET", profileMethod.get());
        assertTrue(profileQuery.get().contains("access_token=test-access-token"));

        assertEquals("T241801003", profile.getId());
        assertEquals("T241801003", profile.getCode());
        assertEquals("测试用户", profile.getName());
        assertEquals("测试用户", profile.getDisplayName());
        assertEquals("T241801003", profile.getIdentifier());
    }

    @Test
    void buildAuthorizeUrlIncludesRequiredParams() {
        OAuthService service = new OAuthService(properties(), new ObjectMapper());
        String url = service.buildAuthorizeUrl("state-1");
        assertTrue(url.startsWith("http://127.0.0.1:"));
        assertTrue(url.contains("response_type=code"));
        assertTrue(url.contains("client_id=test-app-id"));
        assertTrue(url.contains("redirect_uri="));
        assertTrue(url.contains("state=state-1"));
    }

    @Test
    void parseProfileHandlesObjectAttributesAndTokenFallback() {
        OAuthService service = new OAuthService(properties(), new ObjectMapper());
        OAuthProfile profile = service.parseProfile(
                "{\"id\":\"T0001\",\"attributes\":{\"CODE\":\"T0001\",\"XM\":\"张三\"}}");
        assertEquals("T0001", profile.getIdentifier());
        assertEquals("T0001", profile.getCode());
        assertEquals("张三", profile.getName());

        assertEquals("abc", service.parseAccessToken("{\"access_token\":\"abc\"}"));
        assertEquals("xyz", service.parseAccessToken("access_token=xyz&token_type=bearer"));
        assertEquals("", service.parseAccessToken("{\"error\":\"invalid\"}"));
    }
}

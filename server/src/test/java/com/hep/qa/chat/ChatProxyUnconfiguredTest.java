package com.hep.qa.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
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

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * SFM 未配置 app-key 时，问答接口应在建记录前直接返回 500。
 */
@SpringBootTest(properties = "app.sfm.app-key=")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class ChatProxyUnconfiguredTest {

    private static final String USERNAME = "t4_chat_unconfigured@inspur.com";

    private static final String PASSWORD = "t4-chat-unconfigured-pass";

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
            user.setDisplayName("T4 未配置问答用户");
            user.setPasswordHash(passwordEncoder.encode(PASSWORD));
            user.setRoleCode("user");
            user.setStatus(1);
            user.setMustChangePassword(false);
            userRepository.insert(user);
            return;
        }
        userRepository.updatePassword(existing.getId(), passwordEncoder.encode(PASSWORD), false);
        userRepository.updateProfile(existing.getId(), "T4 未配置问答用户", "user", 1);
    }

    @Test
    void unconfiguredAppKeyReturns500WithoutCreatingRecord() throws Exception {
        String token = loginAs();

        mockMvc.perform(post("/api/chat/completions")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(chatBody()))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("SFM 服务尚未配置"));

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM qa_record WHERE username = ?", Integer.class, USERNAME);
        assertEquals(Integer.valueOf(0), count, "配置缺失时不应创建 pending 记录");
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

    private String chatBody() throws Exception {
        ObjectNode root = objectMapper.createObjectNode();
        ArrayNode messages = root.putArray("messages");
        ObjectNode message = messages.addObject();
        message.put("role", "user");
        message.put("content", "未配置时的问题");
        root.put("stream", true);
        return objectMapper.writeValueAsString(root);
    }
}

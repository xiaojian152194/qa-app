package com.hep.qa.auth;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 生产默认关闭本地账号密码登录，全部用户必须走统一认证。
 */
@SpringBootTest(properties = "app.local-login-enabled=false")
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LocalLoginDisabledTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void localPasswordLoginIsRejectedWhenDisabled() throws Exception {
        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"admin@inspur.com\",\"password\":\"inspur@inspur.com\"}"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.errorMsg").value("请使用统一认证登录"));
    }
}

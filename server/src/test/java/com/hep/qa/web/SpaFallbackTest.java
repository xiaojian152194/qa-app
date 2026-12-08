package com.hep.qa.web;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.forwardedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 静态资源与 SPA fallback 配置测试。
 *
 * <p>MockMvc 对 {@code forward:} 只记录转发地址，不真正分发，
 * 因此无需在测试 classpath 放 index.html。</p>
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SpaFallbackTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void spaRouteForwardsToIndexHtml() throws Exception {
        mockMvc.perform(get("/qa-records"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));

        mockMvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));

        mockMvc.perform(get("/chat"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));

        mockMvc.perform(get("/qa-records/123"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));

        mockMvc.perform(get("/a/b/c"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl("/index.html"));
    }

    @Test
    void apiRoutesAreNotForwarded() throws Exception {
        mockMvc.perform(get("/api/health"))
                .andExpect(status().isOk())
                .andExpect(forwardedUrl(null));

        // 未登录先被 AuthInterceptor 拦截，但不应被 SPA fallback 接管
        mockMvc.perform(get("/api/unknown/path"))
                .andExpect(status().isUnauthorized())
                .andExpect(forwardedUrl(null));
    }

    @Test
    void assetPathsWithExtensionAreNotForwarded() throws Exception {
        mockMvc.perform(get("/assets/app.js"))
                .andExpect(status().isNotFound())
                .andExpect(forwardedUrl(null));

        mockMvc.perform(get("/api/not-exist"))
                .andExpect(status().isUnauthorized())
                .andExpect(forwardedUrl(null));
    }
}

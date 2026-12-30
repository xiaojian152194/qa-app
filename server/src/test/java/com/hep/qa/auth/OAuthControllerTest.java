package com.hep.qa.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import javax.servlet.http.Cookie;
import java.util.List;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 统一认证回调集成测试：首次登录自动建号、管理员白名单、JWT 签发。
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class OAuthControllerTest {

    private static final String ADMIN_ID = "T241801003";

    private static final String NORMAL_ID = "T999900001";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @MockBean
    private OAuthService oauthService;

    @BeforeEach
    void setUp() {
        jdbcTemplate.update("DELETE FROM sys_user WHERE username IN (?, ?)", ADMIN_ID, NORMAL_ID);
        when(oauthService.buildAuthorizeUrl(anyString()))
                .thenAnswer(invocation -> "https://cas.example/oauth2.0/authorize?state=" + invocation.getArgument(0));
    }

    @Test
    void firstLoginWithWhitelistedIdCreatesAdminAndIssuesToken() throws Exception {
        OAuthProfile profile = profile(ADMIN_ID, "测试管理员");
        when(oauthService.fetchProfile("code-admin")).thenReturn(profile);

        String state = startAuthorize("/qa-records");
        MvcResult callback = mockMvc.perform(get("/api/auth/oauth/callback")
                        .param("code", "code-admin")
                        .param("state", state)
                        .cookie(new Cookie("gjswz-oauth-state", state)))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/oauth/callback")))
                .andReturn();

        String token = extractTokenCookie(callback);
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(ADMIN_ID))
                .andExpect(jsonPath("$.data.displayName").value("测试管理员"))
                .andExpect(jsonPath("$.data.role").value("admin"));

        java.util.Map<String, Object> user = jdbcTemplate.queryForMap(
                "SELECT role_code, auth_source, external_id FROM sys_user WHERE username = ?", ADMIN_ID);
        assertEquals("admin", user.get("role_code"));
        assertEquals("oauth", user.get("auth_source"));
        assertEquals(ADMIN_ID, user.get("external_id"));
        Integer successLogs = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM login_record WHERE username = ? AND success = 1", Integer.class, ADMIN_ID);
        assertTrue(successLogs != null && successLogs >= 1);
    }

    @Test
    void firstLoginWithNormalIdCreatesOrdinaryUserAndFallsBackToCookieState() throws Exception {
        OAuthProfile profile = profile(NORMAL_ID, "普通学生");
        when(oauthService.fetchProfile("code-normal")).thenReturn(profile);

        String state = startAuthorize("/chat");
        MvcResult callback = mockMvc.perform(get("/api/auth/oauth/callback")
                        .param("code", "code-normal")
                        .cookie(new Cookie("gjswz-oauth-state", state)))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/oauth/callback")))
                .andReturn();

        String token = extractTokenCookie(callback);
        mockMvc.perform(get("/api/auth/me").header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.username").value(NORMAL_ID))
                .andExpect(jsonPath("$.data.role").value("user"));
        java.util.Map<String, Object> user = jdbcTemplate.queryForMap(
                "SELECT role_code, auth_source FROM sys_user WHERE username = ?", NORMAL_ID);
        assertEquals("user", user.get("role_code"));
        assertEquals("oauth", user.get("auth_source"));
    }

    @Test
    void invalidStateRedirectsToLoginWithError() throws Exception {
        mockMvc.perform(get("/api/auth/oauth/callback")
                        .param("code", "code-x")
                        .param("state", "invalid-state"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/login?oauth_error=")));
    }

    private String startAuthorize(String redirect) throws Exception {
        MvcResult result = mockMvc.perform(get("/api/auth/oauth/authorize").param("redirect", redirect))
                .andExpect(status().is3xxRedirection())
                .andReturn();
        List<String> cookies = result.getResponse().getHeaders("Set-Cookie");
        String state = null;
        for (String cookie : cookies) {
            if (cookie.startsWith("gjswz-oauth-state=")) {
                state = cookie.substring("gjswz-oauth-state=".length()).split(";")[0];
            }
        }
        assertNotNull(state, "authorize 应写入 oauth state Cookie");
        return state;
    }

    private static OAuthProfile profile(String id, String name) {
        OAuthProfile profile = new OAuthProfile();
        profile.setId(id);
        profile.setCode(id);
        profile.setName(name);
        return profile;
    }

    private static String extractTokenCookie(MvcResult result) {
        List<String> cookies = result.getResponse().getHeaders("Set-Cookie");
        for (String cookie : cookies) {
            if (cookie.startsWith("gjswz-token=")) {
                return cookie.substring("gjswz-token=".length()).split(";")[0];
            }
        }
        throw new AssertionError("回调应写入登录 token Cookie");
    }
}

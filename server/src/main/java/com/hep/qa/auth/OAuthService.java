package com.hep.qa.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hep.qa.common.ApiException;
import com.hep.qa.config.OAuthProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 学校统一认证 CAS OAuth2.0 客户端。
 *
 * <p>协议依据提供的 OAuth2.0Demo：
 * 1) 浏览器跳转 /authorize?response_type=code&client_id=...&redirect_uri=...；
 * 2) 后端 PUT /accessToken?client_id=...&client_secret=...&code=...&redirect_uri=... 换取 token；
 * 3) 后端 GET /profile?access_token=... 获取用户信息。</p>
 */
@Service
public class OAuthService {

    private static final Logger log = LoggerFactory.getLogger(OAuthService.class);

    private static final Pattern ACCESS_TOKEN_PATTERN =
            Pattern.compile("\"access_token\"\\s*:\\s*\"([^\"]+)\"");

    private final OAuthProperties properties;

    private final ObjectMapper objectMapper;

    public OAuthService(OAuthProperties properties, ObjectMapper objectMapper) {
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    /** 构造统一认证授权跳转地址 */
    public String buildAuthorizeUrl(String state) {
        if (!properties.isConfigured()) {
            throw new ApiException(503, "统一认证服务尚未配置");
        }
        String base = properties.getAuthorizeUrl();
        String sep = base.contains("?") ? "&" : "?";
        return base + sep
                + "response_type=code"
                + "&client_id=" + encode(properties.getAppId())
                + "&redirect_uri=" + encode(properties.getCallbackUrl())
                + "&state=" + encode(state);
    }

    /** code -> access_token -> profile */
    public OAuthProfile fetchProfile(String code) {
        if (!properties.isConfigured()) {
            throw new ApiException(503, "统一认证服务尚未配置");
        }
        if (code == null || code.trim().isEmpty()) {
            throw new ApiException(400, "缺少统一认证授权码");
        }
        String accessToken = fetchAccessToken(code.trim());
        String profileJson = fetchProfileJson(accessToken);
        return parseProfile(profileJson);
    }

    private String fetchAccessToken(String code) {
        String query = "client_id=" + encode(properties.getAppId())
                + "&client_secret=" + encode(properties.getAppSecret())
                + "&code=" + encode(code)
                + "&redirect_uri=" + encode(properties.getCallbackUrl());
        String url = appendQuery(properties.getTokenUrl(), query);
        HttpResult result = request(properties.getTokenMethod(), url);
        if (result.status < 200 || result.status >= 300) {
            log.warn("统一认证 accessToken 接口返回异常状态：{}", result.status);
            throw new ApiException(502, "统一认证服务异常，请稍后重试");
        }
        String token = parseAccessToken(result.body);
        if (token.isEmpty()) {
            log.warn("统一认证 accessToken 响应中未找到 access_token");
            throw new ApiException(502, "统一认证服务异常，请稍后重试");
        }
        return token;
    }

    private String fetchProfileJson(String accessToken) {
        String url = appendQuery(properties.getProfileUrl(), "access_token=" + encode(accessToken));
        HttpResult result = request("GET", url);
        if (result.status < 200 || result.status >= 300) {
            log.warn("统一认证 profile 接口返回异常状态：{}", result.status);
            throw new ApiException(502, "统一认证服务异常，请稍后重试");
        }
        return result.body;
    }

    String parseAccessToken(String body) {
        if (body == null || body.trim().isEmpty()) {
            return "";
        }
        try {
            JsonNode root = objectMapper.readTree(body);
            if (root != null && root.isArray() && root.size() > 0) {
                root = root.get(0);
            }
            if (root != null) {
                String token = root.path("access_token").asText("");
                if (!token.isEmpty()) {
                    return token;
                }
            }
        } catch (Exception ignored) {
            // 非 JSON 时继续用正则兜底
        }
        Matcher matcher = ACCESS_TOKEN_PATTERN.matcher(body);
        if (matcher.find()) {
            return matcher.group(1);
        }
        // 兼容 form-urlencoded 响应 access_token=xxx
        for (String part : body.split("&")) {
            int idx = part.indexOf('=');
            if (idx > 0 && "access_token".equals(part.substring(0, idx).trim())) {
                return part.substring(idx + 1).trim();
            }
        }
        return "";
    }

    OAuthProfile parseProfile(String body) {
        if (body == null || body.trim().isEmpty()) {
            throw new ApiException(502, "统一认证用户信息为空");
        }
        JsonNode root;
        try {
            root = objectMapper.readTree(body);
        } catch (Exception ex) {
            log.warn("统一认证 profile 返回非 JSON 内容");
            throw new ApiException(502, "统一认证用户信息格式异常");
        }
        if (root == null) {
            throw new ApiException(502, "统一认证用户信息为空");
        }
        if (root.isArray() && root.size() > 0) {
            root = root.get(0);
        }

        Map<String, String> attrs = new LinkedHashMap<String, String>();
        JsonNode attributes = root.get("attributes");
        if (attributes != null) {
            if (attributes.isArray()) {
                for (JsonNode item : attributes) {
                    if (item != null && item.isObject()) {
                        collectAttributes(item, attrs);
                    }
                }
            } else if (attributes.isObject()) {
                collectAttributes(attributes, attrs);
            }
        }
        // 某些版本可能把属性直接放在根节点下，缺失时兜底读取
        if (!attrs.containsKey("CODE") && root.has("CODE")) {
            attrs.put("CODE", root.path("CODE").asText(""));
        }
        if (!attrs.containsKey("XM") && root.has("XM")) {
            attrs.put("XM", root.path("XM").asText(""));
        }

        OAuthProfile profile = new OAuthProfile();
        profile.setId(text(root, "id"));
        profile.setCode(attrs.get("CODE"));
        profile.setName(attrs.get("XM"));
        profile.setAttributes(attrs);
        if (profile.getIdentifier() == null || profile.getIdentifier().isEmpty()) {
            throw new ApiException(502, "统一认证未返回用户唯一标识");
        }
        return profile;
    }

    private static void collectAttributes(JsonNode node, Map<String, String> attrs) {
        Iterator<Map.Entry<String, JsonNode>> fields = node.fields();
        while (fields.hasNext()) {
            Map.Entry<String, JsonNode> field = fields.next();
            JsonNode value = field.getValue();
            if (value == null || value.isNull()) {
                continue;
            }
            if (value.isArray() && value.size() > 0) {
                value = value.get(0);
            }
            attrs.put(field.getKey(), value.isValueNode() ? value.asText("") : value.toString());
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        return value.isMissingNode() || value.isNull() ? "" : value.asText("");
    }

    private HttpResult request(String method, String url) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setRequestMethod(method == null || method.trim().isEmpty() ? "GET" : method.trim());
            connection.setConnectTimeout(properties.getConnectTimeoutMs());
            connection.setReadTimeout(properties.getReadTimeoutMs());
            connection.setRequestProperty("Accept", "application/json");
            connection.setInstanceFollowRedirects(false);
            int status = connection.getResponseCode();
            InputStream stream = status >= 200 && status < 300
                    ? connection.getInputStream()
                    : connection.getErrorStream();
            String body = stream == null ? "" : readAll(stream);
            return new HttpResult(status, body);
        } catch (IOException ex) {
            log.warn("调用统一认证接口失败：{}", ex.getClass().getSimpleName());
            throw new ApiException(502, "统一认证服务暂时不可用，请稍后重试");
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static String readAll(InputStream stream) throws IOException {
        try (InputStream input = stream;
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
            return new String(output.toByteArray(), StandardCharsets.UTF_8);
        }
    }

    private static String appendQuery(String url, String query) {
        if (url == null) {
            return "";
        }
        return url + (url.contains("?") ? "&" : "?") + query;
    }

    private static String encode(String value) {
        try {
            return URLEncoder.encode(value == null ? "" : value, "UTF-8");
        } catch (Exception ex) {
            return "";
        }
    }

    private static final class HttpResult {
        private final int status;
        private final String body;

        private HttpResult(int status, String body) {
            this.status = status;
            this.body = body;
        }
    }
}

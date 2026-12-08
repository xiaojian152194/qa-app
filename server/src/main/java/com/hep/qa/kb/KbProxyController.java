package com.hep.qa.kb;

import com.hep.qa.common.ApiException;
import com.hep.qa.config.SfmProperties;
import com.hep.qa.security.RequireRole;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * SFM 知识库列表代理（仅管理员）。
 *
 * <p>注入 Authorization / x-sfm-workspacecode 后透传请求体、响应体与 HTTP 状态码；
 * 网关返回 4xx/5xx 时也把原始 JSON 交给前端，便于展示具体业务错误。</p>
 */
@RestController
@RequestMapping("/api/kb")
@RequireRole("admin")
public class KbProxyController {

    private static final Logger log = LoggerFactory.getLogger(KbProxyController.class);

    private static final String KB_LIST_PATH =
            "/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/kortex/api/kb/list";

    private static final int CONNECT_TIMEOUT_MS = 10_000;

    private static final int READ_TIMEOUT_MS = 60_000;

    private final SfmProperties sfmProperties;

    public KbProxyController(SfmProperties sfmProperties) {
        this.sfmProperties = sfmProperties;
    }

    @PostMapping("/list")
    public ResponseEntity<byte[]> list(@RequestBody(required = false) String body) {
        if (!sfmProperties.isConfigured()) {
            throw new ApiException(500, "SFM 服务尚未配置");
        }
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(sfmProperties.resolve(KB_LIST_PATH)).openConnection();
            connection.setRequestMethod("POST");
            connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
            connection.setReadTimeout(READ_TIMEOUT_MS);
            connection.setDoOutput(true);
            connection.setRequestProperty("Authorization", "Bearer " + sfmProperties.getAppKey().trim());
            connection.setRequestProperty("x-sfm-workspacecode",
                    sfmProperties.getWorkspaceCode() == null ? "" : sfmProperties.getWorkspaceCode());
            connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
            connection.setRequestProperty("Accept", "application/json");

            byte[] payload = body == null ? new byte[0] : body.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
                output.flush();
            }

            int status = connection.getResponseCode();
            InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
            byte[] responseBody = stream == null ? new byte[0] : readAll(stream);
            log.debug("知识库代理返回 HTTP {}，{} 字节", status, responseBody.length);

            return ResponseEntity.status(status)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(responseBody);
        } catch (IOException ex) {
            log.warn("知识库代理请求失败：{}", ex.getMessage());
            throw new ApiException(502, "知识库服务请求失败");
        } finally {
            if (connection != null) {
                connection.disconnect();
            }
        }
    }

    private static byte[] readAll(InputStream stream) throws IOException {
        try (InputStream input = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[4096];
            int read;
            while ((read = input.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
            return buffer.toByteArray();
        }
    }
}

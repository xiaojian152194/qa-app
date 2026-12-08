package com.hep.qa.chat;

import com.hep.qa.config.SfmProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * SFM 流式问答网关客户端（HttpURLConnection 实现，兼容 Java 8）。
 *
 * <p>只负责 HTTP 与 SSE 行的拆分，并把每条 {@code data:} 的 JSON 原文交给回调；
 * 业务字段解析在 {@link ChatStreamState} 中完成。</p>
 */
@Component
public class SfmClient {

    private static final Logger log = LoggerFactory.getLogger(SfmClient.class);

    private static final String CHAT_PATH =
            "/xlm-gateway-rqvmdc/sfm-api-gateway/gateway/opentrek-chat/v2/completions";

    private static final int CONNECT_TIMEOUT_MS = 10_000;

    private static final int READ_TIMEOUT_MS = 300_000;

    private static final int ERROR_BODY_MAX_LENGTH = 2000;

    private final SfmProperties sfmProperties;

    public SfmClient(SfmProperties sfmProperties) {
        this.sfmProperties = sfmProperties;
    }

    /**
     * 发起流式请求并逐条回调。方法在调用线程中同步阻塞，直到流结束或回调返回 false。
     *
     * @throws SfmException               连接 / 读取 / 网关非 2xx 错误
     * @throws ClientDisconnectedException 回调（向前端写 SSE）时客户端已断开
     */
    public void streamChat(String requestJson, DataHandler handler) {
        HttpURLConnection connection = null;
        long startedAt = System.currentTimeMillis();
        try {
            connection = openConnection(requestJson);
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new SfmException("SFM 服务返回 HTTP " + status + readErrorBody(connection));
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String data = extractData(line);
                    if (data == null) {
                        continue;
                    }
                    boolean keep;
                    try {
                        keep = handler.onData(data);
                    } catch (IOException ex) {
                        // 回调异常只可能来自 SseEmitter.send，即客户端已断开
                        throw new ClientDisconnectedException(ex);
                    }
                    if (!keep) {
                        break;
                    }
                }
            }
        } catch (SfmException | ClientDisconnectedException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new SfmException("SFM 连接异常：" + ex.getMessage(), ex);
        } finally {
            if (connection != null) {
                connection.disconnect();
                log.debug("SFM 流结束，耗时 {}ms", System.currentTimeMillis() - startedAt);
            }
        }
    }

    private HttpURLConnection openConnection(String requestJson) throws IOException {
        URL url = new URL(sfmProperties.resolve(CHAT_PATH));
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(READ_TIMEOUT_MS);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + sfmProperties.getAppKey().trim());
        connection.setRequestProperty("appCode",
                sfmProperties.getAppCode() == null ? "" : sfmProperties.getAppCode());
        connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        connection.setRequestProperty("Accept", "text/event-stream");

        byte[] payload = requestJson.getBytes(StandardCharsets.UTF_8);
        connection.setFixedLengthStreamingMode(payload.length);
        try (OutputStream output = connection.getOutputStream()) {
            output.write(payload);
            output.flush();
        }
        return connection;
    }

    /**
     * 从一行 SSE 中提取 JSON 原文；注释、空行、{@code [DONE]} 等非 JSON 行返回 null。
     */
    private static String extractData(String line) {
        if (line == null || line.isEmpty() || line.startsWith(":")) {
            return null;
        }
        if (!line.startsWith("data:")) {
            return null;
        }
        String data = line.substring("data:".length()).trim();
        if (data.isEmpty() || "[DONE]".equals(data) || !data.startsWith("{")) {
            return null;
        }
        return data;
    }

    private static String readErrorBody(HttpURLConnection connection) {
        InputStream stream = connection.getErrorStream();
        if (stream == null) {
            return "";
        }
        try (InputStream input = stream) {
            ByteArrayOutputStream buffer = new ByteArrayOutputStream();
            byte[] chunk = new byte[1024];
            int read;
            while ((read = input.read(chunk)) != -1) {
                buffer.write(chunk, 0, read);
            }
            String body = new String(buffer.toByteArray(), StandardCharsets.UTF_8).trim();
            if (body.length() > ERROR_BODY_MAX_LENGTH) {
                body = body.substring(0, ERROR_BODY_MAX_LENGTH);
            }
            return body.isEmpty() ? "" : "：" + body;
        } catch (IOException ex) {
            return "";
        }
    }

    /**
     * 单条 SSE 数据处理回调。
     */
    public interface DataHandler {

        /**
         * @param json data: 行中的 JSON 原文
         * @return true 继续读取；false 主动结束（例如 finish=true）
         */
        boolean onData(String json) throws IOException;
    }

    /**
     * SFM 侧连接或响应异常（与客户端断开区分，便于记录 error / stopped）。
     */
    public static class SfmException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public SfmException(String message) {
            super(message);
        }

        public SfmException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    /**
     * 向前端写 SSE 时客户端已断开。
     */
    public static class ClientDisconnectedException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public ClientDisconnectedException(Throwable cause) {
            super("客户端断开", cause);
        }
    }
}

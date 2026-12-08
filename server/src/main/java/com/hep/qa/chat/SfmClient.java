package com.hep.qa.chat;

import com.hep.qa.config.SfmProperties;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.SocketTimeoutException;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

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

    private static final int ERROR_BODY_MAX_LENGTH = 2000;

    /** 读取超时可配置，避免客户端断开后 worker 长时间占用线程 */
    private final int readTimeoutMs;

    private final SfmProperties sfmProperties;

    public SfmClient(SfmProperties sfmProperties,
                     @Value("${app.chat.read-timeout-seconds:30}") int readTimeoutSeconds) {
        this.sfmProperties = sfmProperties;
        int seconds = readTimeoutSeconds > 0 ? readTimeoutSeconds : 30;
        this.readTimeoutMs = seconds * 1000;
    }

    /**
     * 发起流式请求并逐条回调。方法在调用线程中同步阻塞，直到流结束或回调返回 false。
     *
     * @param requestJson   透传给 SFM 的请求体
     * @param sessionId     前端本地会话 id（非空时作为 x-session-id 转发）
     * @param control       连接控制句柄：客户端断开时由回调 abort，以便尽快结束阻塞读
     * @param handler       SSE 数据处理回调
     * @throws SfmException               连接 / 读取 / 网关非 2xx 错误
     * @throws ClientDisconnectedException 客户端断开（写 SSE 失败或被主动 abort）
     */
    public void streamChat(String requestJson, String sessionId, StreamControl control,
                           DataHandler handler) {
        // 打开连接前先判中止：客户端已走则不再向 SFM 发无意义请求
        if (control != null && control.isAborted()) {
            throw new ClientDisconnectedException(null);
        }
        HttpURLConnection connection = null;
        long startedAt = System.currentTimeMillis();
        try {
            connection = openConnection(requestJson, sessionId, control);
            if (control != null && control.isAborted()) {
                throw new ClientDisconnectedException(null);
            }
            int status = connection.getResponseCode();
            if (status < 200 || status >= 300) {
                throw new SfmException("SFM 服务返回 HTTP " + status + readErrorBody(connection));
            }
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(connection.getInputStream(), StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    if (control != null && control.isAborted()) {
                        throw new ClientDisconnectedException(null);
                    }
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
        } catch (SocketTimeoutException ex) {
            // 主动断连后底层连接可能先触发读超时；仍按客户端断开处理，避免误报 SFM 超时
            if (control != null && control.isAborted()) {
                throw new ClientDisconnectedException(ex);
            }
            throw new SfmException("SFM 响应超时", ex);
        } catch (SfmException | ClientDisconnectedException ex) {
            throw ex;
        } catch (IOException ex) {
            // 主动断连会关闭底层 socket，这里按客户端断开处理，而不是误报 SFM 错误
            if (control != null && control.isAborted()) {
                throw new ClientDisconnectedException(ex);
            }
            throw new SfmException("SFM 连接异常：" + ex.getMessage(), ex);
        } finally {
            if (control != null && connection != null) {
                control.detach(connection);
            }
            if (connection != null) {
                try {
                    // abort 的守护线程可能已并发 close 同一连接；JDK 未保证线程安全，兜底吞掉
                    connection.disconnect();
                } catch (Throwable ignored) {
                    log.debug("关闭 SFM 连接时忽略异常: {}", ignored.toString());
                }
                log.debug("SFM 流结束，耗时 {}ms", System.currentTimeMillis() - startedAt);
            }
        }
    }

    private HttpURLConnection openConnection(String requestJson, String sessionId,
                                             StreamControl control) throws IOException {
        URL url = new URL(sfmProperties.resolve(CHAT_PATH));
        HttpURLConnection connection = (HttpURLConnection) url.openConnection();
        connection.setRequestMethod("POST");
        connection.setConnectTimeout(CONNECT_TIMEOUT_MS);
        connection.setReadTimeout(readTimeoutMs);
        connection.setDoOutput(true);
        connection.setRequestProperty("Authorization", "Bearer " + sfmProperties.getAppKey().trim());
        connection.setRequestProperty("appCode",
                sfmProperties.getAppCode() == null ? "" : sfmProperties.getAppCode());
        connection.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        connection.setRequestProperty("Accept", "text/event-stream");
        if (sessionId != null && !sessionId.isEmpty()) {
            connection.setRequestProperty("x-session-id", sessionId);
        }

        // 在真正读写前登记，客户端断开时可从其它线程 disconnect 掉阻塞中的连接
        if (control != null) {
            control.attach(connection);
        }
        try {
            byte[] payload = requestJson.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(payload.length);
            try (OutputStream output = connection.getOutputStream()) {
                output.write(payload);
                output.flush();
            }
            return connection;
        } catch (IOException ex) {
            if (control != null) {
                control.detach(connection);
            }
            connection.disconnect();
            throw ex;
        }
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
     * 单次流式请求的连接控制句柄，供 SseEmitter 生命周期回调主动断连。
     */
    public static class StreamControl {

        private final AtomicReference<HttpURLConnection> connection =
                new AtomicReference<HttpURLConnection>();

        private final AtomicBoolean aborted = new AtomicBoolean(false);

        /**
         * 标记客户端已断开，并把关闭底层连接的动作放到独立守护线程。
         *
         * <p>JDK 8 的 {@code ChunkedInputStream} read/close 都是 synchronized，
         * 在 Tomcat/Spring 异步回调线程里直接 disconnect 会被阻塞到读超时（实测可达数分钟），
         * 这里必须保证 abort 本身立即返回。</p>
         */
        public void abort() {
            aborted.set(true);
            HttpURLConnection current = connection.getAndSet(null);
            if (current == null) {
                return;
            }
            Thread closer = new Thread(() -> {
                try {
                    current.disconnect();
                } catch (Exception ex) {
                    log.debug("关闭 SFM 连接失败：{}", ex.getMessage());
                }
            }, "sfm-abort");
            closer.setDaemon(true);
            closer.start();
        }

        public boolean isAborted() {
            return aborted.get();
        }

        void attach(HttpURLConnection current) {
            connection.set(current);
        }

        void detach(HttpURLConnection current) {
            connection.compareAndSet(current, null);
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
     * 客户端已断开：写 SSE 失败，或 SseEmitter 生命周期回调主动 abort。
     */
    public static class ClientDisconnectedException extends RuntimeException {

        private static final long serialVersionUID = 1L;

        public ClientDisconnectedException(Throwable cause) {
            super("客户端断开", cause);
        }
    }
}

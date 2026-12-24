package com.hep.qa.chat;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.hep.qa.chat.dto.ChatMessage;
import com.hep.qa.chat.dto.ChatRequest;
import com.hep.qa.common.ApiException;
import com.hep.qa.config.SfmProperties;
import com.hep.qa.security.CurrentUser;
import com.hep.qa.security.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.ExecutorService;

/**
 * SFM 问答代理：鉴权 → 校验 → 建 pending 记录 → 后台流式透传并落库。
 *
 * <p>对前端保持与 SFM 相同的 SSE 帧格式（{@code data:{json}\n\n}），
 * 前端解析逻辑无需改动。</p>
 */
@RestController
@RequestMapping("/api/chat")
public class ChatProxyController {

    private static final Logger log = LoggerFactory.getLogger(ChatProxyController.class);

    private static final int MAX_QUESTION_LENGTH = 4000;

    private static final int MAX_SESSION_ID_LENGTH = 64;

    private static final long SSE_TIMEOUT_MS = 0L;

    private final ChatRecordService chatRecordService;

    private final SfmClient sfmClient;

    private final SfmProperties sfmProperties;

    private final ObjectMapper objectMapper;

    private final ExecutorService sfmExecutor;

    public ChatProxyController(ChatRecordService chatRecordService,
                               SfmClient sfmClient,
                               SfmProperties sfmProperties,
                               ObjectMapper objectMapper,
                               @Qualifier("sfmExecutor") ExecutorService sfmExecutor) {
        this.chatRecordService = chatRecordService;
        this.sfmClient = sfmClient;
        this.sfmProperties = sfmProperties;
        this.objectMapper = objectMapper;
        this.sfmExecutor = sfmExecutor;
    }

    @PostMapping("/completions")
    public SseEmitter completions(@RequestBody ChatRequest request,
                                  @RequestHeader(value = "x-session-id", required = false) String sessionId,
                                  @RequestHeader(value = "x-conversation-id", required = false) String conversationId) {
        // 1. 鉴权（普通用户也可使用问答）
        CurrentUser user = UserContext.require();

        // 2. 参数校验必须在返回 SseEmitter 之前完成，否则状态码已无法修改
        String question = resolveQuestion(request);
        if (!sfmProperties.isConfigured()) {
            throw new ApiException(500, "SFM 服务尚未配置");
        }
        // body 的 session_id 优先于 header x-session-id
        String bodySessionId = request.getSessionId();
        String resolvedSessionId = normalizeSessionId(
                bodySessionId != null && !bodySessionId.trim().isEmpty() ? bodySessionId : sessionId);
        String resolvedConversationId = normalizeSessionId(conversationId);
        if (resolvedConversationId == null) {
            // 兼容未传会话 id 的旧客户端；新前端每次新建会话会生成稳定的 UUID
            resolvedConversationId = resolvedSessionId != null
                    ? resolvedSessionId
                    : UUID.randomUUID().toString();
        }
        request.setStream(Boolean.TRUE);
        String requestJson;
        try {
            requestJson = objectMapper.writeValueAsString(request);
        } catch (JsonProcessingException ex) {
            throw new ApiException(500, "问答请求序列化失败");
        }

        // 3. 先落 pending 记录拿到 id
        long recordId = chatRecordService.begin(
                user.getId(), user.getUsername(), resolvedSessionId, resolvedConversationId, question);

        // 4. 异步连接 SFM 并逐条写回；客户端断开时通过 StreamControl 主动结束阻塞读
        SseEmitter emitter = new SseEmitter(SSE_TIMEOUT_MS);
        SfmClient.StreamControl control = new SfmClient.StreamControl();
        emitter.onCompletion(control::abort);
        emitter.onTimeout(() -> {
            control.abort();
            completeQuietly(emitter);
        });
        emitter.onError(ex -> control.abort());

        long startMs = System.currentTimeMillis();
        ChatStreamState state = new ChatStreamState();
        try {
            sfmExecutor.execute(() -> stream(recordId, emitter, control, state,
                    requestJson, resolvedSessionId, startMs));
        } catch (RuntimeException ex) {
            // 线程池拒绝（RejectedExecutionException）或其它提交异常：不能把 pending 记录留在库里
            log.warn("问答任务提交失败，记录 {} 标记 error：{}", recordId, ex.getMessage());
            control.abort();
            failQuietly(recordId, state, "服务繁忙", "error", startMs);
            throw new ApiException(503, "问答服务繁忙，请稍后重试");
        }
        return emitter;
    }

    /**
     * 后台线程：读取 SFM 流 → 原样转发 → 累积结果 → 更新记录。
     */
    private void stream(long recordId, SseEmitter emitter, SfmClient.StreamControl control,
                        ChatStreamState state, String requestJson, String sessionId, long startMs) {
        try {
            sfmClient.streamChat(requestJson, sessionId, control, json -> {
                // 先转发给前端，保证前端收到的帧与 SFM 完全一致
                emitter.send(SseEmitter.event().data(json));
                JsonNode node;
                try {
                    node = objectMapper.readTree(json);
                } catch (JsonProcessingException ex) {
                    log.debug("跳过无法解析的 SSE 数据：{}", ex.getOriginalMessage());
                    return true;
                }
                return state.consume(node);
            });

            if (state.getErrorMessage() != null) {
                log.warn("SFM 问答返回错误，记录 {}：{}", recordId, state.getErrorMessage());
                failQuietly(recordId, state, state.getErrorMessage(), "error", startMs);
                completeQuietly(emitter);
                return;
            }
            // EOF 但没有 finish=true：不能当作成功
            if (!state.isFinished()) {
                log.warn("SFM 流意外结束（无 finish），记录 {} 标记 error", recordId);
                failQuietly(recordId, state, "SFM 流意外结束", "error", startMs);
                completeQuietly(emitter);
                return;
            }

            chatRecordService.finish(recordId, state.getServerSessionId(), state.getAnswer(),
                    state.getCitationsJson(), state.getStatistics(), startMs);
            completeQuietly(emitter);
        } catch (SfmClient.ClientDisconnectedException ex) {
            log.info("问答客户端断开，记录 {} 标记 stopped", recordId);
            failQuietly(recordId, state, "客户端断开", "stopped", startMs);
            // 客户端已断开时 complete 可能抛 IllegalStateException，不能让它把状态覆盖为 error
            completeQuietly(emitter);
        } catch (SfmClient.SfmException ex) {
            log.warn("SFM 问答流失败，记录 {}：{}", recordId, ex.getMessage());
            failQuietly(recordId, state, ex.getMessage(), "error", startMs);
            completeWithErrorQuietly(emitter, ex);
        } catch (Exception ex) {
            log.error("问答流处理异常，记录 {}", recordId, ex);
            failQuietly(recordId, state, ex.getMessage() == null ? "服务端异常" : ex.getMessage(),
                    "error", startMs);
            completeWithErrorQuietly(emitter, ex);
        }
    }

    /**
     * 记录更新失败不能影响 SSE 收尾，因此单独兜底。
     */
    private void failQuietly(long recordId, ChatStreamState state, String errorMessage,
                             String status, long startMs) {
        try {
            chatRecordService.fail(recordId, state.getServerSessionId(), state.getAnswer(),
                    state.getCitationsJson(), state.getStatistics(), errorMessage, status, startMs);
        } catch (Exception ex) {
            log.error("更新问答记录 {} 为 {} 失败", recordId, status, ex);
        }
    }

    private static void completeQuietly(SseEmitter emitter) {
        try {
            emitter.complete();
        } catch (Exception ex) {
            log.debug("结束 SSE 失败（客户端可能已断开）：{}", ex.getMessage());
        }
    }

    private static void completeWithErrorQuietly(SseEmitter emitter, Throwable cause) {
        try {
            emitter.completeWithError(cause);
        } catch (Exception ex) {
            log.debug("异常结束 SSE 失败（客户端可能已断开）：{}", ex.getMessage());
        }
    }

    /**
     * 校验 messages 最后一条必须是 user 且内容为 1~4000 字符。
     */
    private String resolveQuestion(ChatRequest request) {
        List<ChatMessage> messages = request == null ? null : request.getMessages();
        if (messages == null || messages.isEmpty()) {
            throw new ApiException(400, "消息不能为空");
        }
        ChatMessage last = messages.get(messages.size() - 1);
        if (last == null || !"user".equals(last.getRole())) {
            throw new ApiException(400, "最后一条消息必须是用户提问");
        }
        String content = last.getContent();
        if (content == null) {
            throw new ApiException(400, "提问内容不能为空");
        }
        String question = content.trim();
        if (question.isEmpty()) {
            throw new ApiException(400, "提问内容不能为空");
        }
        if (question.length() > MAX_QUESTION_LENGTH) {
            throw new ApiException(400, "提问内容不能超过 4000 字符");
        }
        return question;
    }

    private static String normalizeSessionId(String sessionId) {
        if (sessionId == null) {
            return null;
        }
        String value = sessionId.trim();
        if (value.isEmpty()) {
            return null;
        }
        return value.length() > MAX_SESSION_ID_LENGTH
                ? value.substring(0, MAX_SESSION_ID_LENGTH)
                : value;
    }
}

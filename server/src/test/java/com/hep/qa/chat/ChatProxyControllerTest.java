package com.hep.qa.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.hep.qa.chat.dto.ChatMessage;
import com.hep.qa.chat.dto.ChatRequest;
import com.hep.qa.common.ApiException;
import com.hep.qa.config.SfmProperties;
import com.hep.qa.security.CurrentUser;
import com.hep.qa.security.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.RejectedExecutionException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 问答控制器单元测试：线程池拒绝时必须清理 pending 记录并返回 503，而不是返回 SseEmitter。
 */
class ChatProxyControllerTest {

    private final ChatRecordService chatRecordService = mock(ChatRecordService.class);

    private final SfmClient sfmClient = mock(SfmClient.class);

    private final SfmProperties sfmProperties = new SfmProperties();

    private final ObjectMapper objectMapper = new ObjectMapper();

    private final ExecutorService sfmExecutor = mock(ExecutorService.class);

    private ChatProxyController controller;

    @BeforeEach
    void setUp() {
        sfmProperties.setBaseUrl("https://ai-yuliao.hep.com.cn");
        sfmProperties.setAppKey("test-key");
        controller = new ChatProxyController(chatRecordService, sfmClient, sfmProperties,
                objectMapper, sfmExecutor);
        UserContext.set(new CurrentUser(7L, "user@inspur.com", "user", false));
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    @Test
    void rejectedExecutionMarksRecordErrorAndReturns503() {
        ChatRequest request = new ChatRequest();
        ChatMessage message = new ChatMessage();
        message.setRole("user");
        message.setContent("线程池拒绝测试");
        request.setMessages(Collections.singletonList(message));

        when(chatRecordService.begin(eq(7L), eq("user@inspur.com"), isNull(), anyString(), eq("线程池拒绝测试")))
                .thenReturn(11L);
        doThrow(new RejectedExecutionException("pool full"))
                .when(sfmExecutor).execute(any(Runnable.class));

        ApiException ex = assertThrows(ApiException.class,
                () -> controller.completions(request, null, null));

        assertEquals(503, ex.getStatus());
        assertEquals("问答服务繁忙，请稍后重试", ex.getMessage());
        verify(chatRecordService).fail(eq(11L), isNull(), eq(""), isNull(),
                any(ChatStatistics.class), eq("服务繁忙"), eq("error"), anyLong());
    }
}

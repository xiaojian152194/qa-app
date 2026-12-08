package com.hep.qa.chat;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SSE 字段累积逻辑单元测试（不依赖 Spring 上下文）。
 */
class ChatStreamStateTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void accumulatesTextAndStatistics() throws Exception {
        ChatStreamState state = new ChatStreamState();

        assertTrue(state.consume(json("{\"id\":\"srv-1\",\"finish\":false,"
                + "\"message\":{\"type\":\"progress\",\"content\":\"\","
                + "\"features\":{\"progress\":\"检索中\"}}}")));
        assertTrue(state.consume(json("{\"id\":\"srv-1\",\"finish\":false,"
                + "\"message\":{\"type\":\"text\",\"content\":\"你好\"}}")));
        assertTrue(state.consume(json("{\"id\":\"srv-1\",\"finish\":false,"
                + "\"message\":{\"type\":\"text\",\"content\":\"世界\"}}")));
        assertTrue(state.consume(json("{\"id\":\"srv-1\",\"finish\":false,"
                + "\"message\":{\"type\":\"doc_citations\",\"content\":\"\","
                + "\"features\":{\"doc_citations\":[{\"metadata\":{\"title\":\"语料A\"}}]}}}")));
        assertFalse(state.consume(json("{\"id\":\"srv-1\",\"finish\":true,"
                + "\"message\":{\"type\":\"statistics\",\"content\":\"\","
                + "\"features\":{\"model\":\"m1\",\"prompt_tokens\":10,\"completion_tokens\":2,"
                + "\"total_tokens\":12,\"first_token_rt\":30,\"tokens_per_sec\":20.5}}}")));

        assertEquals("你好世界", state.getAnswer());
        assertEquals("srv-1", state.getServerSessionId());
        assertEquals("[{\"metadata\":{\"title\":\"语料A\"}}]", state.getCitationsJson());
        assertEquals("m1", state.getStatistics().getModel());
        assertEquals(Integer.valueOf(10), state.getStatistics().getPromptTokens());
        assertEquals(Integer.valueOf(2), state.getStatistics().getCompletionTokens());
        assertEquals(Integer.valueOf(12), state.getStatistics().getTotalTokens());
        assertEquals(Integer.valueOf(30), state.getStatistics().getFirstTokenRt());
        assertEquals(0, new BigDecimal("20.5").compareTo(state.getStatistics().getTokensPerSec()));
        assertTrue(state.isFinished());
        assertNull(state.getErrorMessage());
    }

    @Test
    void textCitationsFillAnswerOnlyWhenNoIncrement() throws Exception {
        ChatStreamState state = new ChatStreamState();

        state.consume(json("{\"id\":\"srv-2\",\"finish\":false,"
                + "\"message\":{\"type\":\"text_citations\",\"content\":\"完整答案\"}}"));

        assertEquals("完整答案", state.getAnswer());

        // 已有 text 增量后，text_citations 全文不得覆盖
        ChatStreamState incremental = new ChatStreamState();
        incremental.consume(json("{\"message\":{\"type\":\"text\",\"content\":\"增量\"}}"));
        incremental.consume(json("{\"message\":{\"type\":\"text_citations\",\"content\":\"完整答案\"}}"));

        assertEquals("增量", incremental.getAnswer());
    }

    @Test
    void textCitationsFallsBackToFeaturesWhenContentEmpty() throws Exception {
        ChatStreamState state = new ChatStreamState();

        state.consume(json("{\"message\":{\"type\":\"text_citations\",\"content\":\"\","
                + "\"features\":{\"text_citations\":[{\"text\":\"前半\"},{\"text\":\"后半\"}]}}}"));

        assertEquals("前半后半", state.getAnswer());
    }

    @Test
    void errorStatusCodeStopsStreamAndKeepsMessage() throws Exception {
        ChatStreamState state = new ChatStreamState();

        boolean keep = state.consume(json("{\"status_code\":\"ERROR\",\"finish\":false,"
                + "\"message\":{\"type\":\"error\",\"content\":\"额度不足\"}}"));

        assertFalse(keep);
        assertTrue(state.isFinished());
        assertEquals("额度不足", state.getErrorMessage());
    }

    private com.fasterxml.jackson.databind.JsonNode json(String value) throws Exception {
        return objectMapper.readTree(value);
    }
}

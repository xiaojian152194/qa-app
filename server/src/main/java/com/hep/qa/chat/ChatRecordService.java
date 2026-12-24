package com.hep.qa.chat;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Service;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDateTime;

/**
 * 问答记录落库：先 INSERT pending 拿到 id，流结束后再 UPDATE 结果。
 *
 * <p>全部 SQL 参数化；error_msg 按表结构截断到 500 字符。</p>
 */
@Service
public class ChatRecordService {

    private static final Logger log = LoggerFactory.getLogger(ChatRecordService.class);

    private static final int ERROR_MSG_MAX_LENGTH = 500;

    private static final String INSERT_SQL = "INSERT INTO qa_record "
            + "(user_id, username, conversation_id, session_id, question, status, created_at) "
            + "VALUES (?, ?, ?, ?, ?, ?, ?)";

    private static final String UPDATE_SQL = "UPDATE qa_record SET "
            + "server_session_id = ?, answer = ?, citations_json = ?, model = ?, prompt_tokens = ?, "
            + "completion_tokens = ?, total_tokens = ?, first_token_rt = ?, tokens_per_sec = ?, "
            + "cost_ms = ?, status = ?, error_msg = ?, finished_at = ? WHERE id = ?";

    private final JdbcTemplate jdbcTemplate;

    public ChatRecordService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 新建一条 pending 记录并返回主键。
     */
    public long begin(long userId, String username, String sessionId, String conversationId, String question) {
        final Timestamp createdAt = Timestamp.valueOf(LocalDateTime.now());
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement statement = connection.prepareStatement(
                    INSERT_SQL, Statement.RETURN_GENERATED_KEYS);
            statement.setLong(1, userId);
            statement.setString(2, username);
            statement.setString(3, conversationId);
            statement.setString(4, sessionId);
            statement.setString(5, question);
            statement.setString(6, "pending");
            statement.setTimestamp(7, createdAt);
            return statement;
        }, keyHolder);
        Number key = keyHolder.getKey();
        if (key == null) {
            throw new IllegalStateException("qa_record 插入后未返回主键");
        }
        return key.longValue();
    }

    /**
     * 正常结束：写入累积答案、引用、统计与耗时。
     */
    public void finish(long id, String serverSessionId, String answer, String citationsJson,
                       ChatStatistics statistics, long startMs) {
        update(id, serverSessionId, answer, citationsJson, statistics, "success", null, startMs);
    }

    /**
     * 异常 / 客户端中断：保留已累积的答案、引用与统计，记录状态与错误信息。
     */
    public void fail(long id, String serverSessionId, String answer, String citationsJson,
                     ChatStatistics statistics, String errorMessage, String status, long startMs) {
        update(id, serverSessionId, answer, citationsJson, statistics, status,
                truncate(errorMessage), startMs);
    }

    private void update(long id, String serverSessionId, String answer, String citationsJson,
                        ChatStatistics statistics, String status, String errorMessage, long startMs) {
        ChatStatistics stats = statistics == null ? new ChatStatistics() : statistics;
        long elapsed = System.currentTimeMillis() - startMs;
        int costMs = elapsed < 0 ? 0 : (elapsed > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) elapsed);
        jdbcTemplate.update(UPDATE_SQL,
                serverSessionId,
                answer,
                citationsJson,
                stats.getModel(),
                stats.getPromptTokens(),
                stats.getCompletionTokens(),
                stats.getTotalTokens(),
                stats.getFirstTokenRt(),
                stats.getTokensPerSec(),
                costMs,
                status,
                errorMessage,
                Timestamp.valueOf(LocalDateTime.now()),
                id);
        log.debug("问答记录 {} 更新为 {}，耗时 {}ms", id, status, costMs);
    }

    private static String truncate(String message) {
        if (message == null) {
            return null;
        }
        return message.length() <= ERROR_MSG_MAX_LENGTH
                ? message
                : message.substring(0, ERROR_MSG_MAX_LENGTH);
    }
}

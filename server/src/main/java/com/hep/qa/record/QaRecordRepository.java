package com.hep.qa.record;

import com.hep.qa.common.DateTimes;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * qa_record 数据访问（JdbcTemplate，全部参数化）。
 */
@Repository
public class QaRecordRepository {

    private static final String SELECT_COLUMNS =
            "id, user_id, username, conversation_id, session_id, server_session_id, question, answer, citations_json, "
                    + "model, prompt_tokens, completion_tokens, total_tokens, first_token_rt, "
                    + "tokens_per_sec, cost_ms, status, error_msg, created_at, finished_at, "
                    + "deleted_flag, deleted_by, deleted_by_username, deleted_at";

    /** 列表列集：citations_json 用 NULL 占位，避免分页时搬运 MEDIUMTEXT，同时兼容行映射 */
    private static final String SELECT_COLUMNS_LITE =
            "id, user_id, username, conversation_id, session_id, server_session_id, question, answer, NULL AS citations_json, "
                    + "model, prompt_tokens, completion_tokens, total_tokens, first_token_rt, "
                    + "tokens_per_sec, cost_ms, status, error_msg, created_at, finished_at, "
                    + "deleted_flag, deleted_by, deleted_by_username, deleted_at";

    private final JdbcTemplate jdbcTemplate;

    public QaRecordRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 分页查询，按 created_at 倒序。
     *
     * <p>动态条件：userId、user（账号或姓名模糊匹配）、keyword 模糊匹配 question/answer、
     * from/to（{@code yyyy-MM-dd HH:mm:ss}）分别作为 created_at 的下界与上界（闭区间）。</p>
     */
    public List<QaRecordEntity> page(Long userId, String user, String keyword, String from, String to,
                                     Boolean deleted, int offset, int size) {
        List<Object> args = new ArrayList<Object>();
        StringBuilder sql = new StringBuilder("SELECT ").append(SELECT_COLUMNS_LITE).append(" FROM qa_record");
        appendConditions(sql, args, userId, user, keyword, from, to, deleted);
        sql.append(" ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?");
        args.add(size);
        args.add(offset);
        return jdbcTemplate.query(sql.toString(), ROW_MAPPER, args.toArray());
    }

    /**
     * 与 {@link #page} 相同条件的总数统计。
     */
    public long count(Long userId, String user, String keyword, String from, String to, Boolean deleted) {
        List<Object> args = new ArrayList<Object>();
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM qa_record");
        appendConditions(sql, args, userId, user, keyword, from, to, deleted);
        Long value = jdbcTemplate.queryForObject(sql.toString(), Long.class, args.toArray());
        return value == null ? 0L : value.longValue();
    }

    /**
     * 查询某个用户自己的问答历史（含引用原文），按时间正序，供前端重建会话。
     *
     * <p>只返回已结束的记录；pending 记录可能来自仍在流式输出或异常中断的请求。</p>
     */
    public List<QaRecordEntity> listByUser(long userId, int limit) {
        return jdbcTemplate.query(
                "SELECT " + SELECT_COLUMNS + " FROM qa_record "
                        + "WHERE user_id = ? AND status <> 'pending' AND deleted_flag = 0 "
                        + "ORDER BY created_at ASC, id ASC LIMIT ?",
                ROW_MAPPER,
                userId,
                limit);
    }

    /** 当前用户已删除会话的 id 列表（用于客户端清理其他设备上的历史缓存） */
    public List<String> listDeletedConversationIds(long userId) {
        return jdbcTemplate.queryForList(
                "SELECT DISTINCT conversation_id FROM qa_record "
                        + "WHERE user_id = ? AND deleted_flag = 1 AND conversation_id IS NOT NULL",
                String.class,
                userId);
    }

    /**
     * 用户删除自己的整个会话：软删除并记录删除人和删除时间。
     *
     * @return 实际更新的记录数
     */
    public int softDeleteConversation(long userId, String conversationId,
                                      long deletedBy, String deletedByUsername) {
        return jdbcTemplate.update(
                "UPDATE qa_record SET deleted_flag = 1, deleted_by = ?, deleted_by_username = ?, "
                        + "deleted_at = ? WHERE user_id = ? AND conversation_id = ? AND deleted_flag = 0",
                deletedBy,
                deletedByUsername,
                Timestamp.valueOf(LocalDateTime.now()),
                userId,
                conversationId);
    }

    /**
     * 批量软删除当前用户自己的多个会话，记录删除人与删除时间。
     *
     * @return 实际更新的记录数
     */
    public int softDeleteConversations(long userId, List<String> conversationIds,
                                       long deletedBy, String deletedByUsername) {
        if (conversationIds == null || conversationIds.isEmpty()) {
            return 0;
        }
        StringBuilder sql = new StringBuilder(
                "UPDATE qa_record SET deleted_flag = 1, deleted_by = ?, deleted_by_username = ?, "
                        + "deleted_at = ? WHERE user_id = ? AND deleted_flag = 0 AND conversation_id IN (");
        List<Object> args = new ArrayList<Object>();
        args.add(deletedBy);
        args.add(deletedByUsername);
        args.add(Timestamp.valueOf(LocalDateTime.now()));
        args.add(userId);
        for (int i = 0; i < conversationIds.size(); i++) {
            if (i > 0) {
                sql.append(", ");
            }
            sql.append("?");
            args.add(conversationIds.get(i));
        }
        sql.append(")");
        return jdbcTemplate.update(sql.toString(), args.toArray());
    }

    public QaRecordEntity findById(long id) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT " + SELECT_COLUMNS + " FROM qa_record WHERE id = ?",
                    ROW_MAPPER,
                    id);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    private static void appendConditions(StringBuilder sql, List<Object> args,
                                         Long userId, String user, String keyword, String from, String to,
                                         Boolean deleted) {
        List<String> conditions = new ArrayList<String>();
        if (userId != null) {
            conditions.add("user_id = ?");
            args.add(userId);
        }
        if (user != null && !user.trim().isEmpty()) {
            // 按账号或姓名查询：username 直接匹配，姓名通过 sys_user.display_name 子查询匹配
            conditions.add("(username LIKE ? OR user_id IN (SELECT id FROM sys_user WHERE display_name LIKE ?))");
            String like = "%" + user.trim() + "%";
            args.add(like);
            args.add(like);
        }
        if (keyword != null && !keyword.trim().isEmpty()) {
            // 括号必须保留：否则 OR 会破坏与其他条件的 AND 关系
            conditions.add("(question LIKE ? OR answer LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
        if (from != null && !from.trim().isEmpty()) {
            conditions.add("created_at >= ?");
            args.add(DateTimes.timestamp(from));
        }
        if (to != null && !to.trim().isEmpty()) {
            conditions.add("created_at <= ?");
            args.add(DateTimes.timestamp(to));
        }
        if (deleted != null) {
            conditions.add("deleted_flag = ?");
            args.add(deleted.booleanValue() ? 1 : 0);
        }
        if (!conditions.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", conditions));
        }
    }

    private static final RowMapper<QaRecordEntity> ROW_MAPPER = new RowMapper<QaRecordEntity>() {
        @Override
        public QaRecordEntity mapRow(ResultSet rs, int rowNum) throws SQLException {
            QaRecordEntity record = new QaRecordEntity();
            record.setId(rs.getLong("id"));
            record.setUserId(rs.getLong("user_id"));
            record.setUsername(rs.getString("username"));
            record.setConversationId(rs.getString("conversation_id"));
            record.setSessionId(rs.getString("session_id"));
            record.setServerSessionId(rs.getString("server_session_id"));
            record.setQuestion(rs.getString("question"));
            record.setAnswer(rs.getString("answer"));
            record.setCitationsJson(rs.getString("citations_json"));
            record.setModel(rs.getString("model"));
            record.setPromptTokens(toInteger(rs, "prompt_tokens"));
            record.setCompletionTokens(toInteger(rs, "completion_tokens"));
            record.setTotalTokens(toInteger(rs, "total_tokens"));
            record.setFirstTokenRt(toInteger(rs, "first_token_rt"));
            record.setTokensPerSec(rs.getBigDecimal("tokens_per_sec"));
            record.setCostMs(toInteger(rs, "cost_ms"));
            record.setStatus(rs.getString("status"));
            record.setErrorMsg(rs.getString("error_msg"));
            record.setCreatedAt(toLocalDateTime(rs.getTimestamp("created_at")));
            record.setFinishedAt(toLocalDateTime(rs.getTimestamp("finished_at")));
            record.setDeleted(rs.getInt("deleted_flag") != 0);
            record.setDeletedBy(toLong(rs, "deleted_by"));
            record.setDeletedByUsername(rs.getString("deleted_by_username"));
            record.setDeletedAt(toLocalDateTime(rs.getTimestamp("deleted_at")));
            return record;
        }
    };

    private static Integer toInteger(ResultSet rs, String column) throws SQLException {
        int value = rs.getInt(column);
        return rs.wasNull() ? null : Integer.valueOf(value);
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private static Long toLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : Long.valueOf(value);
    }
}

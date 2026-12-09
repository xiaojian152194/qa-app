package com.hep.qa.auth;

import com.hep.qa.common.DateTimes;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * login_record 数据访问（JdbcTemplate）。
 */
@Repository
public class LoginRecordRepository {

    private static final String INSERT_SQL =
            "INSERT INTO login_record (user_id, username, success, ip, user_agent, message, login_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";

    private static final String SELECT_COLUMNS =
            "id, user_id, username, success, ip, user_agent, message, login_at";

    private final JdbcTemplate jdbcTemplate;

    public LoginRecordRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 写入一条登录记录。userId 可为 null（用户不存在）。
     */
    public void insert(Long userId, String username, boolean success, String ip, String userAgent, String message) {
        Object[] args = new Object[]{
                userId,
                truncate(username, 64),
                success ? 1 : 0,
                truncate(ip, 64),
                truncate(userAgent, 255),
                truncate(message, 255),
                Timestamp.valueOf(LocalDateTime.now())
        };
        // 显式指定 SQL 类型，保证 userId 为 null 时 MySQL / H2 都能正确绑定
        int[] argTypes = new int[]{
                Types.BIGINT, Types.VARCHAR, Types.INTEGER,
                Types.VARCHAR, Types.VARCHAR, Types.VARCHAR, Types.TIMESTAMP
        };
        jdbcTemplate.update(INSERT_SQL, args, argTypes);
    }

    /**
     * 分页查询，按登录时间倒序。
     *
     * <p>动态条件：userId、user（账号或姓名模糊匹配）、success（true/false）、
     * from/to（{@code yyyy-MM-dd HH:mm:ss}）。</p>
     */
    public List<LoginRecordEntity> page(Long userId, String user, Boolean success, String from, String to,
                                        int offset, int size) {
        List<Object> args = new ArrayList<Object>();
        StringBuilder sql = new StringBuilder("SELECT ").append(SELECT_COLUMNS).append(" FROM login_record");
        appendConditions(sql, args, userId, user, success, from, to);
        sql.append(" ORDER BY login_at DESC, id DESC LIMIT ? OFFSET ?");
        args.add(size);
        args.add(offset);
        return jdbcTemplate.query(sql.toString(), ROW_MAPPER, args.toArray());
    }

    /**
     * 与 {@link #page} 相同条件的总数统计。
     */
    public long count(Long userId, String user, Boolean success, String from, String to) {
        List<Object> args = new ArrayList<Object>();
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM login_record");
        appendConditions(sql, args, userId, user, success, from, to);
        Long value = jdbcTemplate.queryForObject(sql.toString(), Long.class, args.toArray());
        return value == null ? 0L : value.longValue();
    }

    private static void appendConditions(StringBuilder sql, List<Object> args,
                                         Long userId, String user, Boolean success, String from, String to) {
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
        if (success != null) {
            conditions.add("success = ?");
            args.add(success.booleanValue() ? 1 : 0);
        }
        if (from != null && !from.trim().isEmpty()) {
            conditions.add("login_at >= ?");
            args.add(DateTimes.timestamp(from));
        }
        if (to != null && !to.trim().isEmpty()) {
            conditions.add("login_at <= ?");
            args.add(DateTimes.timestamp(to));
        }
        if (!conditions.isEmpty()) {
            sql.append(" WHERE ").append(String.join(" AND ", conditions));
        }
    }

    private static final RowMapper<LoginRecordEntity> ROW_MAPPER = new RowMapper<LoginRecordEntity>() {
        @Override
        public LoginRecordEntity mapRow(ResultSet rs, int rowNum) throws SQLException {
            LoginRecordEntity record = new LoginRecordEntity();
            record.setId(rs.getLong("id"));
            record.setUserId(toLong(rs, "user_id"));
            record.setUsername(rs.getString("username"));
            record.setSuccess(rs.getInt("success") != 0);
            record.setIp(rs.getString("ip"));
            record.setUserAgent(rs.getString("user_agent"));
            record.setMessage(rs.getString("message"));
            record.setLoginAt(toLocalDateTime(rs.getTimestamp("login_at")));
            return record;
        }
    };

    private static Long toLong(ResultSet rs, String column) throws SQLException {
        long value = rs.getLong(column);
        return rs.wasNull() ? null : Long.valueOf(value);
    }

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}

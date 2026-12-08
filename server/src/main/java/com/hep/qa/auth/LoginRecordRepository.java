package com.hep.qa.auth;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;

/**
 * login_record 数据访问（JdbcTemplate）。
 */
@Repository
public class LoginRecordRepository {

    private static final String INSERT_SQL =
            "INSERT INTO login_record (user_id, username, success, ip, user_agent, message, login_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?)";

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

    private static String truncate(String value, int maxLength) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLength ? value : value.substring(0, maxLength);
    }
}

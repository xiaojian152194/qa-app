package com.hep.qa.user;

import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * sys_user 数据访问（JdbcTemplate）。
 */
@Repository
public class UserRepository {

    private static final String SELECT_COLUMNS =
            "id, username, display_name, password_hash, role_code, status, must_change_password, "
                    + "auth_source, external_id, created_at, updated_at, last_login_at";

    /** 列表列集：password_hash 用 NULL 占位，避免把哈希搬到内存，同时兼容行映射 */
    private static final String SELECT_COLUMNS_LITE =
            "id, username, display_name, NULL AS password_hash, role_code, status, must_change_password, "
                    + "auth_source, external_id, created_at, updated_at, last_login_at";

    private static final String INSERT_SQL =
            "INSERT INTO sys_user (username, display_name, password_hash, role_code, status, "
                    + "must_change_password, created_at, updated_at, last_login_at, auth_source, external_id) "
                    + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

    private final JdbcTemplate jdbcTemplate;

    public UserRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public UserEntity findByUsername(String username) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT " + SELECT_COLUMNS + " FROM sys_user WHERE username = ?",
                    ROW_MAPPER,
                    username);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    public UserEntity findById(long id) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT " + SELECT_COLUMNS + " FROM sys_user WHERE id = ?",
                    ROW_MAPPER,
                    id);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    public UserEntity findByExternalId(String externalId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT " + SELECT_COLUMNS + " FROM sys_user WHERE external_id = ?",
                    ROW_MAPPER,
                    externalId);
        } catch (EmptyResultDataAccessException ex) {
            return null;
        }
    }

    /**
     * 新增用户并回填自增主键。
     *
     * @return 新用户 id
     */
    public long insert(final UserEntity user) {
        final LocalDateTime now = LocalDateTime.now();
        final LocalDateTime createdAt = user.getCreatedAt() != null ? user.getCreatedAt() : now;
        final LocalDateTime updatedAt = user.getUpdatedAt() != null ? user.getUpdatedAt() : now;

        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(new org.springframework.jdbc.core.PreparedStatementCreator() {
            @Override
            public PreparedStatement createPreparedStatement(Connection con) throws SQLException {
                PreparedStatement ps = con.prepareStatement(INSERT_SQL, Statement.RETURN_GENERATED_KEYS);
                ps.setString(1, user.getUsername());
                ps.setString(2, user.getDisplayName());
                ps.setString(3, user.getPasswordHash());
                ps.setString(4, user.getRoleCode());
                ps.setInt(5, user.getStatus());
                ps.setInt(6, user.isMustChangePassword() ? 1 : 0);
                ps.setTimestamp(7, Timestamp.valueOf(createdAt));
                ps.setTimestamp(8, Timestamp.valueOf(updatedAt));
                if (user.getLastLoginAt() == null) {
                    ps.setNull(9, Types.TIMESTAMP);
                } else {
                    ps.setTimestamp(9, Timestamp.valueOf(user.getLastLoginAt()));
                }
                ps.setString(10, user.getAuthSource() == null ? "local" : user.getAuthSource());
                ps.setString(11, user.getExternalId());
                return ps;
            }
        }, keyHolder);

        Number key = keyHolder.getKey();
        long id = key == null ? 0L : key.longValue();
        user.setId(id);
        return id;
    }

    public void updateProfile(long id, String displayName, String roleCode, int status) {
        jdbcTemplate.update(
                "UPDATE sys_user SET display_name = ?, role_code = ?, status = ?, updated_at = ? WHERE id = ?",
                displayName, roleCode, status, Timestamp.valueOf(LocalDateTime.now()), id);
    }

    public void deleteById(long id) {
        jdbcTemplate.update("DELETE FROM sys_user WHERE id = ?", id);
    }

    public void updatePassword(long id, String hash, boolean mustChange) {
        jdbcTemplate.update(
                "UPDATE sys_user SET password_hash = ?, must_change_password = ?, updated_at = ? WHERE id = ?",
                hash, mustChange ? 1 : 0, Timestamp.valueOf(LocalDateTime.now()), id);
    }

    public void updateLastLogin(long id, LocalDateTime time) {
        jdbcTemplate.update("UPDATE sys_user SET last_login_at = ? WHERE id = ?",
                Timestamp.valueOf(time), id);
    }

    /** 统一认证登录时刷新姓名、外部标识与角色（必须改密标记统一清理） */
    public void updateOAuthProfile(long id, String displayName, String externalId,
                                   String roleCode, boolean mustChange) {
        jdbcTemplate.update(
                "UPDATE sys_user SET display_name = ?, external_id = ?, role_code = ?, "
                        + "must_change_password = ?, updated_at = ? WHERE id = ?",
                displayName,
                externalId,
                roleCode,
                mustChange ? 1 : 0,
                Timestamp.valueOf(LocalDateTime.now()),
                id);
    }

    public long countAll() {
        return queryCount("SELECT COUNT(*) FROM sys_user", null);
    }

    public long countAdmins() {
        return queryCount("SELECT COUNT(*) FROM sys_user WHERE role_code = 'admin'", null);
    }

    /**
     * 统计「启用中的管理员」数量（role_code='admin' 且 status=1）。
     *
     * <p>与 {@link #countAdmins()} 语义不同：后者只看角色不看状态。
     * 删除 / 降级 / 禁用管理员前的「至少保留一个启用管理员」校验必须使用本方法。</p>
     */
    public long countActiveAdmins() {
        return queryCount("SELECT COUNT(*) FROM sys_user WHERE role_code = 'admin' AND status = 1", null);
    }

    /**
     * 分页查询，keyword 模糊匹配 username / display_name。
     */
    public List<UserEntity> page(String keyword, int offset, int size) {
        StringBuilder sql = new StringBuilder("SELECT ").append(SELECT_COLUMNS_LITE).append(" FROM sys_user");
        List<Object> args = new ArrayList<Object>();
        appendKeywordCondition(sql, args, keyword);
        sql.append(" ORDER BY id ASC LIMIT ? OFFSET ?");
        args.add(size);
        args.add(offset);
        return jdbcTemplate.query(sql.toString(), ROW_MAPPER, args.toArray());
    }

    public long count(String keyword) {
        StringBuilder sql = new StringBuilder("SELECT COUNT(*) FROM sys_user");
        List<Object> args = new ArrayList<Object>();
        appendKeywordCondition(sql, args, keyword);
        return queryCount(sql.toString(), args.toArray());
    }

    private void appendKeywordCondition(StringBuilder sql, List<Object> args, String keyword) {
        if (keyword != null && !keyword.trim().isEmpty()) {
            // 括号包裹，避免将来追加 AND 条件时 OR 破坏优先级
            sql.append(" WHERE (username LIKE ? OR display_name LIKE ?)");
            String like = "%" + keyword.trim() + "%";
            args.add(like);
            args.add(like);
        }
    }

    private long queryCount(String sql, Object[] args) {
        Long value = args == null
                ? jdbcTemplate.queryForObject(sql, Long.class)
                : jdbcTemplate.queryForObject(sql, Long.class, args);
        return value == null ? 0L : value.longValue();
    }

    private static final RowMapper<UserEntity> ROW_MAPPER = new RowMapper<UserEntity>() {
        @Override
        public UserEntity mapRow(ResultSet rs, int rowNum) throws SQLException {
            UserEntity user = new UserEntity();
            user.setId(rs.getLong("id"));
            user.setUsername(rs.getString("username"));
            user.setDisplayName(rs.getString("display_name"));
            user.setPasswordHash(rs.getString("password_hash"));
            user.setRoleCode(rs.getString("role_code"));
            user.setAuthSource(rs.getString("auth_source"));
            user.setExternalId(rs.getString("external_id"));
            user.setStatus(rs.getInt("status"));
            user.setMustChangePassword(rs.getInt("must_change_password") != 0);
            user.setCreatedAt(toLocalDateTime(rs.getTimestamp("created_at")));
            user.setUpdatedAt(toLocalDateTime(rs.getTimestamp("updated_at")));
            user.setLastLoginAt(toLocalDateTime(rs.getTimestamp("last_login_at")));
            return user;
        }
    };

    private static LocalDateTime toLocalDateTime(Timestamp timestamp) {
        return timestamp == null ? null : timestamp.toLocalDateTime();
    }
}

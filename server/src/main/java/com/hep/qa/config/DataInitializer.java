package com.hep.qa.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Timestamp;
import java.time.LocalDateTime;

/**
 * 启动时的数据初始化：内置角色与初始管理员，幂等执行。
 */
@Component
public class DataInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);

    private final JdbcTemplate jdbcTemplate;

    private final PasswordEncoder passwordEncoder;

    private final String adminUsername;

    private final String adminPassword;

    public DataInitializer(JdbcTemplate jdbcTemplate,
                           PasswordEncoder passwordEncoder,
                           @Value("${app.init-admin.username}") String adminUsername,
                           @Value("${app.init-admin.password}") String adminPassword) {
        this.jdbcTemplate = jdbcTemplate;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        initRoles();
        initAdmin();
        initUserColumns();
        initQaRecordColumns();
        initIndexes();
    }

    /** 统一认证接入：补齐用户来源与外部身份字段（幂等） */
    private void initUserColumns() {
        ensureColumn("sys_user", "auth_source", "VARCHAR(16) NOT NULL DEFAULT 'local'");
        ensureColumn("sys_user", "external_id", "VARCHAR(64)");
        try {
            jdbcTemplate.update(
                    "UPDATE sys_user SET auth_source = 'local' WHERE auth_source IS NULL OR auth_source = ''");
        } catch (Exception ex) {
            log.warn("初始化 sys_user.auth_source 失败（可忽略，不影响功能）：{}", ex.getMessage());
        }
    }

    /** 为已存在的数据库补齐会话与软删除字段，并回填历史记录的会话 id（幂等） */
    private void initQaRecordColumns() {
        ensureColumn("qa_record", "conversation_id", "VARCHAR(64)");
        ensureColumn("qa_record", "deleted_flag", "TINYINT NOT NULL DEFAULT 0");
        ensureColumn("qa_record", "deleted_by", "BIGINT");
        ensureColumn("qa_record", "deleted_by_username", "VARCHAR(64)");
        ensureColumn("qa_record", "deleted_at", "DATETIME");
        try {
            jdbcTemplate.update(
                    "UPDATE qa_record SET conversation_id = "
                            + "COALESCE(session_id, server_session_id, CONCAT('legacy-', id)) "
                            + "WHERE conversation_id IS NULL OR conversation_id = ''");
        } catch (Exception ex) {
            log.warn("回填 conversation_id 失败（可忽略，不影响功能）：{}", ex.getMessage());
        }
    }

    private void ensureColumn(String table, String column, String definition) {
        try {
            if (columnExists(table, column)) {
                return;
            }
            jdbcTemplate.execute("ALTER TABLE " + table + " ADD COLUMN " + column + " " + definition);
            log.info("已新增字段：{}.{}", table, column);
        } catch (Exception ex) {
            log.warn("新增字段 {}.{} 失败（可忽略，不影响功能）：{}", table, column, ex.getMessage());
        }
    }

    private boolean columnExists(String table, String column) throws Exception {
        if (jdbcTemplate.getDataSource() == null) {
            return false;
        }
        try (Connection connection = jdbcTemplate.getDataSource().getConnection();
             ResultSet rs = connection.getMetaData().getColumns(
                     connection.getCatalog(), null, table, null)) {
            while (rs.next()) {
                if (column.equalsIgnoreCase(rs.getString("COLUMN_NAME"))) {
                    return true;
                }
            }
        }
        return false;
    }

    /**
     * 为列表查询补二级索引（幂等：先查元数据，存在则跳过）。
     * MySQL 8 不支持 CREATE INDEX IF NOT EXISTS，因此用 JDBC 元数据判断。
     */
    private void initIndexes() {
        ensureIndex("qa_record", "idx_qa_created", "(created_at, id)");
        ensureIndex("qa_record", "idx_qa_user_created", "(user_id, created_at)");
        ensureIndex("qa_record", "idx_qa_user_conversation", "(user_id, conversation_id)");
        ensureIndex("sys_user", "idx_user_external_id", "(external_id)");
        ensureIndex("login_record", "idx_login_created", "(login_at)");
        ensureIndex("login_record", "idx_login_user", "(user_id)");
    }

    private void ensureIndex(String table, String indexName, String columns) {
        try {
            if (indexExists(table, indexName)) {
                return;
            }
            jdbcTemplate.execute("CREATE INDEX " + indexName + " ON " + table + " " + columns);
            log.info("已创建索引：{}", indexName);
        } catch (Exception ex) {
            log.warn("创建索引 {} 失败（可忽略，不影响功能）：{}", indexName, ex.getMessage());
        }
    }

    private boolean indexExists(String table, String indexName) throws Exception {
        if (jdbcTemplate.getDataSource() == null) {
            return false;
        }
        try (Connection connection = jdbcTemplate.getDataSource().getConnection();
             ResultSet rs = connection.getMetaData().getIndexInfo(null, null, table, false, false)) {
            while (rs.next()) {
                if (indexName.equalsIgnoreCase(rs.getString("INDEX_NAME"))) {
                    return true;
                }
            }
        }
        return false;
    }

    private void initRoles() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_role", Long.class);
        if (count != null && count > 0) {
            return;
        }
        jdbcTemplate.update("INSERT INTO sys_role (code, name, description) VALUES (?, ?, ?)",
                "admin", "管理员", "系统管理员，可管理用户与查看全部记录");
        jdbcTemplate.update("INSERT INTO sys_role (code, name, description) VALUES (?, ?, ?)",
                "user", "普通用户", "仅可使用智能问答");
        log.info("初始化系统角色：admin / user");
    }

    private void initAdmin() {
        Long count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_user", Long.class);
        if (count != null && count > 0) {
            log.info("sys_user 已有数据，跳过初始管理员创建");
            return;
        }
        LocalDateTime now = LocalDateTime.now();
        jdbcTemplate.update(
                "INSERT INTO sys_user (username, display_name, password_hash, role_code, status, "
                        + "must_change_password, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?)",
                adminUsername,
                "管理员",
                passwordEncoder.encode(adminPassword),
                "admin",
                1,
                1,
                Timestamp.valueOf(now),
                Timestamp.valueOf(now));
        log.info("已创建初始管理员账号：{}（首次登录需修改密码）", adminUsername);
    }
}

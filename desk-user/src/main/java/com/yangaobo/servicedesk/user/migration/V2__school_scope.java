package com.yangaobo.servicedesk.user.migration;

import java.sql.SQLException;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * 切换到学校授权关系。原组织须经人工映射，不能自动取得校园权限。
 *
 * @author yangaobo
 */
public class V2__school_scope extends BaseJavaMigration {
    /**
     * {@inheritDoc}
     */
    @Override
    public void migrate(Context context) throws SQLException {
        var connection = context.getConnection();
        try (var statement = connection.createStatement()) {
            try (var rows = statement.executeQuery("SELECT id FROM sys_organization WHERE organization_type='CUSTOMER' LIMIT 1")) {
                if (rows.next()) throw new SQLException("原服务组织待核实，请先在独立校园库完成身份映射");
            }
            statement.execute("""
                    CREATE TABLE sys_user_school_scope (
                      user_id VARCHAR(32) NOT NULL, school_id VARCHAR(32) NOT NULL, granted_by VARCHAR(32) NOT NULL,
                      created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                      PRIMARY KEY(user_id,school_id), KEY idx_school_users(school_id,user_id),
                      FOREIGN KEY(user_id) REFERENCES sys_user(id),
                      FOREIGN KEY(school_id) REFERENCES sys_organization(id),
                      FOREIGN KEY(granted_by) REFERENCES sys_user(id)
                    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin
                    """);
            statement.execute("DROP TABLE sys_user_customer_scope");
        }
    }
}

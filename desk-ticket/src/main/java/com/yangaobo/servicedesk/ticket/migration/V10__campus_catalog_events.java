package com.yangaobo.servicedesk.ticket.migration;

import java.sql.SQLException;

import org.flywaydb.core.api.migration.BaseJavaMigration;
import org.flywaydb.core.api.migration.Context;

/**
 * 移除旧资格模型，将教学服务、场所和设备维护统一记入目录审计。
 *
 * @author yangaobo
 */
public class V10__campus_catalog_events extends BaseJavaMigration {
    /**
     * {@inheritDoc}
     */
    @Override
    public void migrate(Context context) throws SQLException {
        try (var statement = context.getConnection().createStatement()) {
            try (var rows = statement.executeQuery("SELECT id FROM it_service_entitlement LIMIT 1")) {
                if (rows.next()) throw new SQLException("旧资格含历史记录，请先在独立校园库完成归档映射");
            }
            statement.execute("""
                    ALTER TABLE sd_ticket DROP FOREIGN KEY fk_sd_ticket__entitlement,
                      DROP CHECK ck_sd_ticket__entitlement_id_contract,
                      DROP INDEX idx_sd_ticket__entitlement, DROP COLUMN entitlement_id
                    """);
            statement.execute("""
                    ALTER TABLE it_service_event DROP FOREIGN KEY fk_it_service_event__entitlement_service,
                      DROP CHECK ck_it_service_event__entitlement_id_contract,
                      DROP CHECK ck_it_service_event__business_1,
                      DROP CHECK ck_it_service_event__event_type_values,
                      DROP INDEX idx_it_service_event__entitlement,
                      DROP INDEX fk_it_service_event__entitlement_service, DROP COLUMN entitlement_id,
                      MODIFY service_item_id VARCHAR(32) NULL,
                      ADD room_id VARCHAR(32), ADD device_id VARCHAR(32),
                      ADD FOREIGN KEY (room_id) REFERENCES it_teaching_space(id),
                      ADD FOREIGN KEY (device_id) REFERENCES it_device(id),
                      ADD INDEX idx_catalog_room(room_id,created_at,id),
                      ADD INDEX idx_catalog_device(device_id,created_at,id),
                      ADD CONSTRAINT ck_catalog_event_target CHECK (
                        (service_item_id IS NOT NULL AND room_id IS NULL AND device_id IS NULL
                          AND event_type IN ('SERVICE_CREATED','SERVICE_UPDATED','SERVICE_DISABLED'))
                        OR (room_id IS NOT NULL AND service_item_id IS NULL AND device_id IS NULL
                          AND event_type IN ('ROOM_CREATED','ROOM_UPDATED','ROOM_RETIRED'))
                        OR (device_id IS NOT NULL AND room_id IS NULL AND service_item_id IS NULL
                          AND event_type IN ('DEVICE_REGISTERED','DEVICE_MOVED','DEVICE_RETIRED')))
                    """);
            statement.execute("RENAME TABLE it_service_event TO it_catalog_event");
            statement.execute("DROP TABLE it_service_entitlement");
        }
    }
}

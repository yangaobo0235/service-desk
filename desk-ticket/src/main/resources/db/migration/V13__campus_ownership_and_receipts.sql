-- 永久结构变更前核对将要退出的冗余事实，旧环境缺映射时保留原记录。
CREATE TEMPORARY TABLE campus_migration_guard (verified INT NOT NULL CHECK (verified=1));
INSERT INTO campus_migration_guard SELECT 0 FROM it_device d
LEFT JOIN it_teaching_space s ON s.id=d.room_id AND s.school_id=d.customer_id
WHERE s.id IS NULL OR (d.location IS NOT NULL AND d.location<>CONCAT(s.building_name,' ',s.room_label))
  OR (d.service_area_code IS NOT NULL AND d.service_area_code<>s.service_area_code) LIMIT 1;
INSERT INTO campus_migration_guard SELECT 0 FROM sd_ticket_event e
LEFT JOIN sd_action_receipt r ON r.id=e.action_receipt_id AND r.ticket_id=e.ticket_id
WHERE (e.client_action_id IS NOT NULL AND NOT(e.client_action_id <=> r.client_action_id))
  OR (e.action_request_hash IS NOT NULL AND NOT(e.action_request_hash <=> r.request_hash))
  OR (e.source_draft_id IS NOT NULL AND NOT(e.source_draft_id <=> r.source_draft_id)) LIMIT 1;
INSERT INTO campus_migration_guard SELECT 0 FROM sd_ticket t WHERE t.source_draft_id IS NOT NULL AND NOT EXISTS (
  SELECT 1 FROM sd_action_receipt r WHERE r.ticket_id=t.id AND r.action_type='CREATE_TICKET' AND r.source_draft_id=t.source_draft_id
) LIMIT 1;
DROP TEMPORARY TABLE campus_migration_guard;

ALTER TABLE sd_onsite_booking DROP FOREIGN KEY fk_booking_ticket_school;
ALTER TABLE sd_ticket DROP FOREIGN KEY fk_sd_ticket__device_customer, DROP FOREIGN KEY fk_sd_ticket_room;
ALTER TABLE it_device DROP FOREIGN KEY fk_it_device_room, DROP CHECK ck_it_device__customer_id_format,
  DROP CHECK ck_it_device__location_contract, DROP CHECK ck_it_device__service_area_code_contract,
  DROP CHECK ck_it_device__area_format, DROP COLUMN location, DROP COLUMN service_area_code,
  MODIFY room_id VARCHAR(32) NOT NULL, RENAME COLUMN customer_id TO school_id,
  ADD CONSTRAINT ck_device_school_id CHECK (REGEXP_LIKE(school_id,'^[0-9a-f]{32}$','c'));
ALTER TABLE it_device ADD CONSTRAINT fk_device_school_room FOREIGN KEY (room_id,school_id) REFERENCES it_teaching_space(id,school_id);
ALTER TABLE sd_ticket DROP CHECK ck_sd_ticket__customer_id_format, DROP CHECK ck_sd_ticket__source_draft_id_format,
  DROP INDEX uk_sd_ticket_source_draft, DROP COLUMN source_draft_id, RENAME COLUMN customer_id TO school_id,
  ADD CONSTRAINT ck_ticket_school_id CHECK (REGEXP_LIKE(school_id,'^[0-9a-f]{32}$','c'));
ALTER TABLE sd_ticket ADD CONSTRAINT fk_ticket_school_room FOREIGN KEY (room_id,school_id) REFERENCES it_teaching_space(id,school_id),
  ADD CONSTRAINT fk_ticket_school_device FOREIGN KEY (device_id,school_id) REFERENCES it_device(id,school_id);
ALTER TABLE sd_onsite_booking ADD CONSTRAINT fk_booking_ticket_school FOREIGN KEY(ticket_id,school_id) REFERENCES sd_ticket(id,school_id);
ALTER TABLE sd_ticket_event DROP CHECK ck_sd_ticket_event__action_receipt,
  DROP CHECK ck_sd_ticket_event__action_request_hash_format, DROP CHECK ck_sd_ticket_event__business_1,
  DROP CHECK ck_sd_ticket_event__client_action_id_format, DROP CHECK ck_sd_ticket_event__source_draft_id_contract,
  DROP INDEX uk_sd_ticket_event_action, DROP INDEX uk_sd_ticket_event__source_draft,
  DROP COLUMN client_action_id, DROP COLUMN source_draft_id, DROP COLUMN action_request_hash;

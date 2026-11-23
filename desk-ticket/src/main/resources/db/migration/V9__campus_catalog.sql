-- 旧类别非空的办公库须先归档，CHECK 校验失败时不授予校园访问权限。
ALTER TABLE it_service_item
  DROP CHECK ck_it_service_item__category_values,
  ADD room_scope VARCHAR(24) NOT NULL DEFAULT 'BOTH',
  ADD duty_queue VARCHAR(16) NOT NULL DEFAULT 'GENERAL',
  ADD CONSTRAINT ck_it_service_item__category_values CHECK (category IN ('TEACHING_AV','TEACHING_SOFTWARE','TERMINAL','NETWORK')),
  ADD CONSTRAINT ck_it_service_item_room_scope CHECK (room_scope IN ('MULTIMEDIA_CLASSROOM','COMPUTER_LAB','BOTH')),
  ADD CONSTRAINT ck_it_service_item_queue CHECK (duty_queue IN ('AV','LAB','NETWORK','GENERAL'));

ALTER TABLE sd_ticket DROP CHECK ck_sd_ticket__business_2,
  ADD duty_queue VARCHAR(16) NOT NULL DEFAULT 'GENERAL',
  ADD CONSTRAINT ck_sd_ticket_queue CHECK (duty_queue IN ('AV','LAB','NETWORK','GENERAL')),
  ADD CONSTRAINT ck_sd_ticket_scope CHECK (((service_item_id IS NULL AND JSON_UNQUOTE(JSON_EXTRACT(service_scope_snapshot,'$.admission_type'))='TRIAGE') OR (service_item_id IS NOT NULL AND JSON_UNQUOTE(JSON_EXTRACT(service_scope_snapshot,'$.admission_type'))='COVERED') OR JSON_UNQUOTE(JSON_EXTRACT(service_scope_snapshot,'$.origin'))='LEGACY_MIGRATION') IS TRUE);

CREATE TABLE it_teaching_space (
  id VARCHAR(32) PRIMARY KEY,
  school_id VARCHAR(32) NOT NULL,
  room_code VARCHAR(64) NOT NULL,
  room_kind VARCHAR(24) NOT NULL,
  campus_name VARCHAR(80) NOT NULL,
  building_name VARCHAR(80) NOT NULL,
  room_label VARCHAR(80) NOT NULL,
  service_area_code VARCHAR(32) NOT NULL,
  status VARCHAR(16) NOT NULL DEFAULT 'ACTIVE',
  created_by VARCHAR(32) NOT NULL,
  updated_by VARCHAR(32) NOT NULL,
  created_at DATETIME(6) NOT NULL,
  updated_at DATETIME(6) NOT NULL,
  row_version BIGINT NOT NULL DEFAULT 0,
  UNIQUE KEY uk_it_teaching_space_code (school_id,room_code),
  UNIQUE KEY uk_it_teaching_space_school (id,school_id),
  KEY idx_it_teaching_space_list (school_id,status,building_name,id),
  CHECK (row_version >= 0 AND room_kind IN ('MULTIMEDIA_CLASSROOM','COMPUTER_LAB') AND status IN ('ACTIVE','RETIRED'))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;

ALTER TABLE sd_ticket ADD room_id VARCHAR(32), ADD room_snapshot JSON,
  ADD CONSTRAINT fk_sd_ticket_room FOREIGN KEY (room_id,customer_id) REFERENCES it_teaching_space(id,school_id),
  ADD CONSTRAINT ck_sd_ticket_room_snapshot CHECK ((room_id IS NULL)=(room_snapshot IS NULL));
ALTER TABLE it_device ADD room_id VARCHAR(32), ADD station_code VARCHAR(64),
  ADD CONSTRAINT fk_it_device_room FOREIGN KEY (room_id,customer_id) REFERENCES it_teaching_space(id,school_id);

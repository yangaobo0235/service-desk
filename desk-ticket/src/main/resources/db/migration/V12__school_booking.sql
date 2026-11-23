-- 迁移前核实历史时段归属。没有关联工单或关联多校时拒绝推断，保留源库供人工映射。
CREATE TEMPORARY TABLE slot_school_mapping (
  slot_id VARCHAR(32) PRIMARY KEY, school_id VARCHAR(32) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_bin;
INSERT INTO slot_school_mapping(slot_id, school_id)
SELECT s.id, CASE WHEN COUNT(DISTINCT t.customer_id) = 1 THEN MIN(t.customer_id) END
FROM sd_onsite_slot s LEFT JOIN sd_onsite_booking b ON b.slot_id=s.id
LEFT JOIN sd_ticket t ON t.id=b.ticket_id GROUP BY s.id;

ALTER TABLE sd_onsite_slot ADD school_id VARCHAR(32) NULL;
ALTER TABLE sd_onsite_booking ADD school_id VARCHAR(32) NULL;
UPDATE sd_onsite_slot s JOIN slot_school_mapping m ON m.slot_id=s.id SET s.school_id=m.school_id;
UPDATE sd_onsite_booking b JOIN sd_ticket t ON t.id=b.ticket_id SET b.school_id=t.customer_id;
DROP TEMPORARY TABLE slot_school_mapping;

ALTER TABLE sd_ticket ADD UNIQUE KEY uk_ticket_id_school (id,customer_id);
ALTER TABLE sd_onsite_booking DROP FOREIGN KEY fk_sd_onsite_booking__slot_area,
  DROP FOREIGN KEY fk_sd_onsite_booking__ticket;
ALTER TABLE sd_onsite_slot MODIFY school_id VARCHAR(32) NOT NULL,
  DROP INDEX uk_sd_onsite_slot_area_start, DROP INDEX uk_sd_onsite_slot_id_area,
  DROP INDEX idx_sd_onsite_slot_area_status_start,
  ADD UNIQUE KEY uk_slot_school_area_start (school_id,service_area_code,starts_at),
  ADD UNIQUE KEY uk_slot_id_school_area (id,school_id,service_area_code),
  ADD INDEX idx_slot_school_area_status (school_id,service_area_code,status,starts_at,id),
  DROP CHECK ck_sd_onsite_slot__window,
  ADD CONSTRAINT ck_slot_window CHECK (booking_opens_at < booking_closes_at AND booking_closes_at <= starts_at
    AND starts_at < ends_at AND DATE(starts_at + INTERVAL 8 HOUR)=DATE(ends_at + INTERVAL 8 HOUR));
ALTER TABLE sd_onsite_booking MODIFY school_id VARCHAR(32) NOT NULL,
  ADD CONSTRAINT fk_booking_ticket_school FOREIGN KEY (ticket_id,school_id) REFERENCES sd_ticket(id,customer_id),
  ADD CONSTRAINT fk_booking_slot_school_area FOREIGN KEY (slot_id,school_id,service_area_code)
    REFERENCES sd_onsite_slot(id,school_id,service_area_code);

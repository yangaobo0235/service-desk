-- 未履约的旧登记人仍由历史事件和原环境备份追溯。
ALTER TABLE sd_onsite_booking DROP CHECK ck_sd_booking_performed;
UPDATE sd_onsite_booking SET performed_by=NULL WHERE finish_result='NOT_PERFORMED';
ALTER TABLE sd_onsite_booking ADD CONSTRAINT ck_booking_attendance CHECK (
  ((status='FINISHED' AND finish_note IS NOT NULL AND REGEXP_LIKE(finish_note,'[^[:space:]]')
    AND ((finish_result='VISITED' AND performed_by IS NOT NULL AND REGEXP_LIKE(performed_by,'^[0-9a-f]{32}$','c'))
      OR (finish_result='NOT_PERFORMED' AND performed_by IS NULL)))
   OR (status<>'FINISHED' AND performed_by IS NULL AND finish_note IS NULL)) IS TRUE);

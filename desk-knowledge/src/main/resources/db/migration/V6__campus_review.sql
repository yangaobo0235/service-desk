ALTER TABLE kb_document_applicability ADD room_id VARCHAR(32),
  ADD INDEX idx_kb_rule_room (room_id,service_item_id);
ALTER TABLE kb_document
  DROP CHECK ck_kb_document_procedure,
  DROP CHECK ck_kb_document_procedure_publish,
  ADD procedure_review_sha256 VARCHAR(64),
  ADD procedure_reviewed_at DATETIME(6),
  ADD procedure_reviewed_by VARCHAR(32),
  DROP COLUMN procedure_validated_sha256,
  DROP COLUMN procedure_validated_at,
  DROP COLUMN procedure_validated_by,
  ADD CONSTRAINT ck_kb_document_procedure CHECK (
    (procedure_definition IS NULL AND procedure_sha256 IS NULL AND procedure_review_sha256 IS NULL
      AND procedure_reviewed_at IS NULL AND procedure_reviewed_by IS NULL)
    OR (procedure_definition IS NOT NULL AND procedure_sha256 IS NOT NULL
      AND JSON_TYPE(procedure_definition)='OBJECT' AND OCTET_LENGTH(CAST(procedure_definition AS CHAR))<=65536
      AND REGEXP_LIKE(procedure_sha256,'^[0-9a-f]{64}$','c')
      AND ((procedure_review_sha256 IS NULL AND procedure_reviewed_at IS NULL AND procedure_reviewed_by IS NULL)
        OR (procedure_review_sha256 IS NOT NULL AND REGEXP_LIKE(procedure_review_sha256,'^[0-9a-f]{64}$','c')
          AND procedure_reviewed_at IS NOT NULL AND procedure_reviewed_at>=created_at
          AND procedure_reviewed_by IS NOT NULL AND REGEXP_LIKE(procedure_reviewed_by,'^[0-9a-f]{32}$','c'))))),
  ADD CONSTRAINT ck_kb_document_procedure_publish CHECK (
    publication_status IN ('DRAFT','DELETED') OR procedure_definition IS NULL OR procedure_review_sha256 IS NOT NULL);

--liquibase formatted sql

--changeset museotekbox:0048-scan-object-kind-action-role
--comment The REUSABLE kind is renamed ACTION_ROLE (types EXIT, RIGHT, WRONG, A, B, C: same behaviour in every experience)
ALTER TABLE scan_objects DROP CONSTRAINT ck_scan_objects_kind;
UPDATE scan_objects SET kind = 'ACTION_ROLE' WHERE kind = 'REUSABLE';
ALTER TABLE scan_objects ADD CONSTRAINT ck_scan_objects_kind CHECK (kind IN ('COLOURED_CARD', 'PRINTED_IMAGE', 'THREE_D_PRINTED_OBJECT', 'ACTION_ROLE', 'DRAFT'));
--rollback ALTER TABLE scan_objects DROP CONSTRAINT ck_scan_objects_kind;
--rollback UPDATE scan_objects SET kind = 'REUSABLE' WHERE kind = 'ACTION_ROLE';
--rollback ALTER TABLE scan_objects ADD CONSTRAINT ck_scan_objects_kind CHECK (kind IN ('COLOURED_CARD', 'PRINTED_IMAGE', 'THREE_D_PRINTED_OBJECT', 'REUSABLE', 'DRAFT'));

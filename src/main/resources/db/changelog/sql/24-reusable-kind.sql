--liquibase formatted sql

--changeset museotekbox:0047-scan-object-kind-reusable
--comment New kind REUSABLE: cards that behave the same in every experience (type EXIT, RIGHT, WRONG, A, B, C)
ALTER TABLE scan_objects DROP CONSTRAINT ck_scan_objects_kind;
ALTER TABLE scan_objects ADD CONSTRAINT ck_scan_objects_kind CHECK (kind IN ('COLOURED_CARD', 'PRINTED_IMAGE', 'THREE_D_PRINTED_OBJECT', 'REUSABLE', 'DRAFT'));
--rollback ALTER TABLE scan_objects DROP CONSTRAINT ck_scan_objects_kind;
--rollback ALTER TABLE scan_objects ADD CONSTRAINT ck_scan_objects_kind CHECK (kind IN ('COLOURED_CARD', 'PRINTED_IMAGE', 'THREE_D_PRINTED_OBJECT', 'DRAFT'));

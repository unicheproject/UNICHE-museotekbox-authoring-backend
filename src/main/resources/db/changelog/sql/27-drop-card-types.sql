--liquibase formatted sql

--changeset museotekbox:0050-drop-card-types
--comment Card types are gone: a card is known by its kind and type, which rules and Boxes use; fixed behaviour (exit, right, wrong, answers) is the ACTION_ROLE kind
ALTER TABLE scan_objects DROP COLUMN scan_object_type_id;
DROP TABLE scan_object_types;
--rollback empty

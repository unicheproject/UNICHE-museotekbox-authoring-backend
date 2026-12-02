--liquibase formatted sql

--changeset museotekbox:0045-scan-object-type
--comment Every scan object is now kind + type + rfid tag + card type. type is what it looks like (the colour, image URL or model reference, empty for a draft), so the colour/image_url/model_ref columns move into it and the per-kind tables go (single-table inheritance on kind). name and reusable are dropped: nothing outside the editor read name, and reusable was replaced by the card type's universal flag
ALTER TABLE scan_objects ADD COLUMN type VARCHAR(255);
UPDATE scan_objects s SET type = c.colour FROM coloured_cards c WHERE c.id = s.id;
UPDATE scan_objects s SET type = p.image_url FROM printed_images p WHERE p.id = s.id;
UPDATE scan_objects s SET type = t.model_ref FROM three_d_printed_objects t WHERE t.id = s.id;
DROP TABLE coloured_cards;
DROP TABLE printed_images;
DROP TABLE three_d_printed_objects;
DROP TABLE drafts;
ALTER TABLE scan_objects DROP COLUMN name;
ALTER TABLE scan_objects DROP COLUMN reusable;
--rollback ALTER TABLE scan_objects ADD COLUMN reusable BOOLEAN NOT NULL DEFAULT FALSE;
--rollback ALTER TABLE scan_objects ADD COLUMN name VARCHAR(255) NOT NULL DEFAULT '';
--rollback CREATE TABLE coloured_cards (id BIGINT PRIMARY KEY, colour VARCHAR(255) NOT NULL, CONSTRAINT fk_coloured_cards_scan_object FOREIGN KEY (id) REFERENCES scan_objects (id));
--rollback CREATE TABLE printed_images (id BIGINT PRIMARY KEY, image_url VARCHAR(255) NOT NULL, CONSTRAINT fk_printed_images_scan_object FOREIGN KEY (id) REFERENCES scan_objects (id));
--rollback CREATE TABLE three_d_printed_objects (id BIGINT PRIMARY KEY, model_ref VARCHAR(255) NOT NULL, CONSTRAINT fk_three_d_printed_objects_scan_object FOREIGN KEY (id) REFERENCES scan_objects (id));
--rollback CREATE TABLE drafts (id BIGINT PRIMARY KEY, CONSTRAINT fk_drafts_scan_object FOREIGN KEY (id) REFERENCES scan_objects (id));
--rollback INSERT INTO coloured_cards (id, colour) SELECT id, type FROM scan_objects WHERE kind = 'COLOURED_CARD';
--rollback INSERT INTO printed_images (id, image_url) SELECT id, type FROM scan_objects WHERE kind = 'PRINTED_IMAGE';
--rollback INSERT INTO three_d_printed_objects (id, model_ref) SELECT id, type FROM scan_objects WHERE kind = 'THREE_D_PRINTED_OBJECT';
--rollback INSERT INTO drafts (id) SELECT id FROM scan_objects WHERE kind = 'DRAFT';
--rollback ALTER TABLE scan_objects DROP COLUMN type;

--changeset museotekbox:0046-scan-object-kind-check
--comment kind is now a plain enum column (no more inheritance); the database also refuses unknown kinds
ALTER TABLE scan_objects ADD CONSTRAINT ck_scan_objects_kind CHECK (kind IN ('COLOURED_CARD', 'PRINTED_IMAGE', 'THREE_D_PRINTED_OBJECT', 'DRAFT'));
--rollback ALTER TABLE scan_objects DROP CONSTRAINT ck_scan_objects_kind;

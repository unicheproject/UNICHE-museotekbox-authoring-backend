--liquibase formatted sql

--changeset museotekbox:0049-experience-card-refs
--comment Experiences wait for kinds of card (kind + type, e.g. COLOURED_CARD/RED) instead of card types. Existing data was test data: rules and scenes lose their card (publish lists them as gaps), and every published copy and Box assignment is wiped, so experiences are published and assigned again
DELETE FROM box_projects;
DELETE FROM published_experiences;
ALTER TABLE published_experiences DROP COLUMN start_card_type_id;
ALTER TABLE published_experiences DROP COLUMN card_type_ids;
ALTER TABLE published_experiences ADD COLUMN start_card_kind VARCHAR(31) NOT NULL;
ALTER TABLE published_experiences ADD COLUMN start_card_type VARCHAR(255);
ALTER TABLE rules DROP COLUMN scan_object_type_id;
ALTER TABLE rules ADD COLUMN card_kind VARCHAR(31);
ALTER TABLE rules ADD COLUMN card_type VARCHAR(255);
ALTER TABLE scenes DROP COLUMN init_card_type_id;
ALTER TABLE scenes ADD COLUMN start_card_kind VARCHAR(31);
ALTER TABLE scenes ADD COLUMN start_card_type VARCHAR(255);
--rollback empty

--liquibase formatted sql

--changeset museotekbox:0051-orderable-action-roles
--comment Action-role cards (EXIT, RIGHT, WRONG, A-D) can be ordered like the other physical cards, since only platform admins create real cards now. A set or order line of kind ACTION_ROLE names its role here; empty for the other kinds
ALTER TABLE card_set_items ADD COLUMN action_role VARCHAR(31);
ALTER TABLE card_order_items ADD COLUMN action_role VARCHAR(31);
--rollback ALTER TABLE card_order_items DROP COLUMN action_role;
--rollback ALTER TABLE card_set_items DROP COLUMN action_role;

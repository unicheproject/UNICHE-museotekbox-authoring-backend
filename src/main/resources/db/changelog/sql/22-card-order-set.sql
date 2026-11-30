--liquibase formatted sql

--changeset museotekbox:0044-card-order-set
--comment The set an order was made from, if any. set_id is emptied if the set is deleted; set_name keeps the set's name as it was when the order was placed, so fulfilling can still name the collection after it
ALTER TABLE card_orders ADD COLUMN set_id BIGINT;
ALTER TABLE card_orders ADD COLUMN set_name VARCHAR(255);
ALTER TABLE card_orders ADD CONSTRAINT fk_card_orders_set FOREIGN KEY (set_id) REFERENCES card_sets (id) ON DELETE SET NULL;
--rollback ALTER TABLE card_orders DROP COLUMN set_name;
--rollback ALTER TABLE card_orders DROP COLUMN set_id;

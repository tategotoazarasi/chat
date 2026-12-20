-- Run once, offline, after backup. Stop on the first error.
DELIMITER //
CREATE PROCEDURE migrate_chat_talk()
BEGIN
    IF EXISTS (
        SELECT t.id FROM talk t
        LEFT JOIN chat_record m ON CONCAT(m.buyer_id, m.shop_id) = t.id
        GROUP BY t.id HAVING COUNT(DISTINCT m.buyer_id, m.shop_id) <> 1
    ) THEN
        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Ambiguous or missing conversation. Resolve legacy IDs first.';
    END IF;
    CREATE TABLE talk_next (
        buyer_id varchar(20) NOT NULL,
        shop_id varchar(20) NOT NULL,
        PRIMARY KEY (buyer_id, shop_id)
    ) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
    INSERT INTO talk_next
    SELECT DISTINCT m.buyer_id, m.shop_id FROM chat_record m
    JOIN talk t ON CONCAT(m.buyer_id, m.shop_id) = t.id;
    ALTER TABLE chat_record MODIFY id INT NOT NULL AUTO_INCREMENT,
        ADD INDEX idx_history (buyer_id, shop_id, timestamp, id);
    RENAME TABLE talk TO talk_legacy, talk_next TO talk;
END//
DELIMITER ;
CALL migrate_chat_talk();
DROP PROCEDURE migrate_chat_talk;
CREATE OR REPLACE VIEW talkrank AS
SELECT id, buyer_id, shop_id, timestamp, content, type, sent, direction
FROM (
    SELECT m.*, ROW_NUMBER() OVER (
        PARTITION BY m.buyer_id, m.shop_id ORDER BY m.timestamp DESC, m.id DESC
    ) AS rn
    FROM chat_record m
    JOIN talk t ON t.buyer_id = m.buyer_id AND t.shop_id = m.shop_id
) ranked
WHERE rn = 1;

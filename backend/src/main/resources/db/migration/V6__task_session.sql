ALTER TABLE task ADD COLUMN session_id VARCHAR(128);
ALTER TABLE task ADD COLUMN conversation_id VARCHAR(128);

UPDATE agent SET message_contract = '{"type":"object","required":["summary"],"properties":{"summary":{"type":"string"}}}'
WHERE message_contract IS NULL OR TRIM(message_contract) = '' OR TRIM(message_contract) = '{}';

UPDATE messages
SET message_id = gen_random_uuid()
WHERE message_id IS NULL;
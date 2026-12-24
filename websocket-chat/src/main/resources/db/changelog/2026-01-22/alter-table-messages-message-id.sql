CREATE EXTENSION IF NOT EXISTS pgcrypto;
ALTER TABLE messages
    ADD COLUMN message_id uuid default gen_random_uuid();
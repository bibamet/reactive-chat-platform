ALTER TABLE files_metadata ADD COLUMN user_id bigint;
ALTER TABLE files_metadata ADD CONSTRAINT files_metadata_user_id FOREIGN KEY (user_id) REFERENCES users(id);
ALTER TABLE files_metadata ADD COLUMN chat_id bigint;
ALTER TABLE files_metadata ADD CONSTRAINT files_metadata_chat_id FOREIGN KEY (chat_id) REFERENCES chats(id);

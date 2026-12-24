CREATE SEQUENCE IF NOT EXISTS users_seq
    START WITH 1
    NO MAXVALUE
    MINVALUE 1
    CACHE 1
    INCREMENT 1;

CREATE TABLE IF NOT EXISTS users (
    id BIGINT PRIMARY KEY DEFAULT NEXTVAL('users_seq'),
    username TEXT UNIQUE NOT NULL,
    password TEXT NOT NULL
);

CREATE SEQUENCE IF NOT EXISTS roles_seq
    START WITH 1
    NO MAXVALUE
    MINVALUE 1
    CACHE 1
    INCREMENT 1;

CREATE TABLE IF NOT EXISTS roles (
    id BIGINT PRIMARY KEY DEFAULT NEXTVAL('roles_seq'),
    name VARCHAR(255) UNIQUE
);

CREATE TABLE IF NOT EXISTS users_roles (
    user_id BIGINT NOT NULL,
    role_id BIGINT NOT NULL,
    CONSTRAINT users_roles_pk_users_roles PRIMARY KEY (user_id, role_id),
    CONSTRAINT users_roles_user_fk FOREIGN KEY (user_id) REFERENCES users(ID),
    CONSTRAINT users_roles_roles_fk FOREIGN KEY (role_id) REFERENCES roles(ID)
);

CREATE SEQUENCE IF NOT EXISTS chats_seq
    START WITH 1
    NO MAXVALUE
    MINVALUE 1
    CACHE 1
    INCREMENT 1;

CREATE TABLE IF NOT EXISTS chats (
    id BIGINT PRIMARY KEY DEFAULT NEXTVAL('chats_seq'),
    title TEXT NOT NULL ,
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP,
    CONSTRAINT chats_user_fk FOREIGN KEY (created_by) REFERENCES users(id)
);

CREATE SEQUENCE IF NOT EXISTS messages_seq
    START WITH 1
    NO MAXVALUE
    MINVALUE 1
    CACHE 1
    INCREMENT 1;

CREATE TABLE IF NOT EXISTS messages (
    id BIGINT PRIMARY KEY DEFAULT NEXTVAL('messages_seq'),
    chat_id BIGINT NOT NULL,
    sender_id BIGINT NOT NULL,
    text TEXT NOT NULL,
    timestamp TIMESTAMP default now() not null,
    CONSTRAINT messages_sender_fk FOREIGN KEY (sender_id) REFERENCES users(id),
    CONSTRAINT messages_chat_fk FOREIGN KEY (chat_id) REFERENCES chats(id)
);

CREATE TABLE IF NOT EXISTS chat_participant (
    chat_id BIGINT,
    user_id BIGINT,
    joined_at TIMESTAMP default now() not null,
    role_in_chat TEXT,
    CONSTRAINT chat_participant_pk_users_chats PRIMARY KEY (chat_id, user_id),
    CONSTRAINT chat_participant_chat_fk FOREIGN KEY (chat_id) REFERENCES chats(ID),
    CONSTRAINT chat_participant_user_fk FOREIGN KEY (user_id) REFERENCES users(ID)
);

CREATE SEQUENCE IF NOT EXISTS message_sent_event_seq
    MINVALUE 1
    INCREMENT 1
    START WITH 1
    NO MAXVALUE
    CACHE 1;

CREATE TABLE IF NOT EXISTS message_sent_event
(
    message_id    uuid not null primary key,
    event_version int,
    event_type    varchar,
    chat_id       bigint,
    sender_id     bigint,
    text          varchar,
    created_at    timestamptz,
    id            bigint default nextval('message_sent_event_seq')
)
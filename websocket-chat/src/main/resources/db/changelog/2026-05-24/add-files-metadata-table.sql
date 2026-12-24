CREATE SEQUENCE IF NOT EXISTS files_metadata_seq
    START WITH 1
    MINVALUE 1
    NO MAXVALUE
    INCREMENT 1
    CACHE 1;

CREATE TABLE IF NOT EXISTS files_metadata
(
    id bigint primary key unique default nextval('files_metadata_seq'),
    message_id bigint,
    bucket varchar,
    object_key varchar,
    original_filename varchar,
    content_type varchar,
    size_bytes bigint,
    CONSTRAINT files_metadata_message_fk FOREIGN KEY (message_id) REFERENCES messages(id)
);
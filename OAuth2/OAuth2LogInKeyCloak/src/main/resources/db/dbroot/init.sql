CREATE SEQUENCE IF NOT EXISTS users_sequence
    START WITH 1
    INCREMENT 1
    MINVALUE 1
    CACHE 1
    NO MAXVALUE;

CREATE TABLE if not exists oauth2_authorized_client
(
    client_registration_id  varchar(100)                            NOT NULL,
    principal_name          varchar(200)                            NOT NULL,
    access_token_type       varchar(100)                            NOT NULL,
    access_token_value      bytea                                   NOT NULL,
    access_token_issued_at  timestamp                               NOT NULL,
    access_token_expires_at timestamp                               NOT NULL,
    access_token_scopes     varchar(1000) DEFAULT NULL,
    refresh_token_value     bytea         DEFAULT NULL,
    refresh_token_issued_at timestamp     DEFAULT NULL,
    created_at              timestamp     DEFAULT CURRENT_TIMESTAMP NOT NULL,
    PRIMARY KEY (client_registration_id, principal_name)
);

create table if not exists users
(
    id               bigint primary key DEFAULT nextval('users_sequence'),
    provider         varchar(50)  not null, -- 'google'
    provider_user_id varchar(255) not null, -- sub
    email            varchar(320),
    name             varchar(255),
    picture_url      text,
    role             varchar(50)  not null default 'ROLE_USER',
    created_at       timestamptz  not null default now(),
    updated_at       timestamptz  not null default now(),
    unique (provider, provider_user_id)
);
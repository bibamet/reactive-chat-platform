ALTER TABLE files_metadata
    ADD COLUMN upload_status varchar(30) DEFAULT 'PENDING' NOT NULL CHECK ( upload_status in ('PENDING', 'UPLOADED', 'FAILED'));

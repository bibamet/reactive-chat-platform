ALTER TABLE files_metadata
    ADD COLUMN uploaded_at timestamp DEFAULT now() NOT NULL;

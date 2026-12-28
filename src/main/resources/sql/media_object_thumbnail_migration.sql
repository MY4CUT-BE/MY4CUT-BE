-- Apply before deploying the thumbnail-enabled server (prod uses ddl-auto: validate).
ALTER TABLE media_objects ADD COLUMN thumbnail_file_key VARCHAR(255) NULL;

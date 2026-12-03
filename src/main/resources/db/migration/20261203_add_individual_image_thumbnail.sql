ALTER TABLE individual_image ADD COLUMN IF NOT EXISTS thumbnail_url VARCHAR(255);

COMMENT ON COLUMN individual_image.thumbnail_url IS 'サムネイル公開URL';

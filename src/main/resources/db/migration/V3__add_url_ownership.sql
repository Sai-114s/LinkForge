-- LinkForge V3 migration: add nullable user_id ownership to urls
-- Safe for legacy rows: existing URLs without an owner remain publicly redirectable
-- while all newly created URLs are bound to the authenticated user.

ALTER TABLE urls
    ADD COLUMN user_id BIGINT;

ALTER TABLE urls
    ADD CONSTRAINT fk_urls_user FOREIGN KEY (user_id) REFERENCES users (id);

CREATE INDEX idx_urls_user_id_created_at ON urls (user_id, created_at DESC);

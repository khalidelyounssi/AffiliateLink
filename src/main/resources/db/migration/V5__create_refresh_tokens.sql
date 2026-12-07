CREATE TABLE profile_refresh_tokens (
    digest VARCHAR(64) PRIMARY KEY,
    profile_id BIGINT NOT NULL REFERENCES profile_profiles(id) ON DELETE CASCADE,
    expires_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX ix_refresh_tokens_profile_id ON profile_refresh_tokens(profile_id);

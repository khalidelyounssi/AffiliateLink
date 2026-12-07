ALTER TABLE profile_profiles ADD COLUMN password_hash VARCHAR(255);

CREATE TABLE profile_administrators (
    id BIGINT PRIMARY KEY REFERENCES profile_profiles(id)
);

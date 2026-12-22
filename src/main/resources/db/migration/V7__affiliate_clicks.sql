CREATE TABLE affiliate_clicks (
    id UUID PRIMARY KEY,
    participation_id BIGINT NOT NULL REFERENCES affiliate_participations(id),
    ip_hash VARCHAR(64) NOT NULL,
    clicked_at TIMESTAMPTZ NOT NULL,
    billable BOOLEAN NOT NULL
);
CREATE INDEX ix_affiliate_click_recent ON affiliate_clicks(participation_id, ip_hash, clicked_at)
    WHERE billable = TRUE;

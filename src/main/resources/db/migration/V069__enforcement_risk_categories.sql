CREATE TABLE enf_risk_category (
    risk_profile_id INTEGER     NOT NULL REFERENCES enf_risk_profile(id) ON DELETE CASCADE,
    category        VARCHAR(50) NOT NULL,
    PRIMARY KEY (risk_profile_id, category)
);

ALTER TABLE enf_application_decision
  ADD COLUMN enf_application_id UUID REFERENCES enf_application (id);

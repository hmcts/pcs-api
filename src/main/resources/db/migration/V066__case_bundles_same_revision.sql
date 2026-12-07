-- A case's bundle can be rendered again at the same revision, such as when the SDK's rendering changes.
ALTER TABLE case_bundles DROP CONSTRAINT case_bundles_case_id_case_revision_key;
CREATE INDEX idx_case_bundles_case_id_case_revision ON case_bundles (case_id, case_revision);

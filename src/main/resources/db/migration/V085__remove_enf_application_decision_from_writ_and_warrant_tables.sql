UPDATE enf_application_decision d
SET enf_application_id = w.enf_application_id
FROM enf_warrant w
WHERE w.enf_application_decision_id = d.id
  AND w.enf_application_id IS NOT NULL
  AND d.enf_application_id IS NULL;

UPDATE enf_application_decision d
SET enf_application_id = wr.enf_application_id
FROM enf_writ wr
WHERE wr.enf_application_decision_id = d.id
  AND wr.enf_application_id IS NOT NULL
  AND d.enf_application_id IS NULL;

ALTER TABLE enf_warrant
  DROP COLUMN enf_application_decision_id;

ALTER TABLE enf_writ
  DROP COLUMN enf_application_decision_id;

ALTER TABLE enf_application_decision
  ALTER COLUMN enf_application_id SET NOT NULL;

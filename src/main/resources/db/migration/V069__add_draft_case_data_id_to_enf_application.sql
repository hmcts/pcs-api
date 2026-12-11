ALTER TABLE draft.draft_case_data
    ADD COLUMN enf_application_id UUID,
    ADD CONSTRAINT draft_case_data_enf_application_id_fk
        FOREIGN KEY (enf_application_id)
        REFERENCES public.enf_application (id)
        ON DELETE SET NULL,
    ADD CONSTRAINT draft_case_data_enf_application_id_unique
        UNIQUE (enf_application_id);

DROP INDEX draft.draft_case_data_organisation_key;

CREATE UNIQUE INDEX draft_case_data_organisation_key
    ON draft.draft_case_data (case_reference, event_id, organisation_id)
    WHERE organisation_id IS NOT NULL
      AND party_id IS NULL
      AND event_id <> 'enforceTheOrder';
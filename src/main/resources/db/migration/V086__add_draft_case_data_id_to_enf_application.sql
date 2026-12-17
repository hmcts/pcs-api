ALTER TABLE public.enf_application
    ADD COLUMN draft_case_data_id INTEGER,
    ADD CONSTRAINT enf_application_draft_case_data_id_fk
        FOREIGN KEY (draft_case_data_id)
        REFERENCES draft.draft_case_data (id)
        ON DELETE SET NULL,
    ADD CONSTRAINT enf_application_draft_case_data_id_unique
        UNIQUE (draft_case_data_id);

DROP INDEX draft.draft_case_data_organisation_key;

CREATE UNIQUE INDEX draft_case_data_organisation_key
    ON draft.draft_case_data (case_reference, event_id, organisation_id)
    WHERE organisation_id IS NOT NULL
      AND party_id IS NULL
      AND event_id <> 'enforceTheOrder';
ALTER TABLE public.enf_application
    ADD COLUMN draft_case_data_id INTEGER,
    ADD CONSTRAINT enf_application_draft_case_data_id_fk
        FOREIGN KEY (draft_case_data_id)
        REFERENCES draft.draft_case_data (id)
        ON DELETE SET NULL,
    ADD CONSTRAINT enf_application_draft_case_data_id_unique
        UNIQUE (draft_case_data_id);
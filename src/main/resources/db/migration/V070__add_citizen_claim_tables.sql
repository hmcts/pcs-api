CREATE TABLE public.citizen_claim_submission (
    id uuid NOT NULL,
    claim_id uuid NOT NULL,
    submitted_claim jsonb NOT NULL,
    created_at timestamp without time zone DEFAULT now() NOT NULL,
    CONSTRAINT citizen_claim_submission_pkey PRIMARY KEY (id),
    CONSTRAINT citizen_claim_submission_claim_id_key UNIQUE (claim_id),
    CONSTRAINT citizen_claim_submission_claim_id_fkey FOREIGN KEY (claim_id) REFERENCES public.claim (id)
);

-- Every way a notice was served, with the date and details of each. notice_of_possession keeps the first
-- of them in serving_method, notice_date and notice_details.
CREATE TABLE public.notice_service_method (
    id uuid NOT NULL,
    notice_of_possession_id integer NOT NULL,
    method varchar(40) NOT NULL,
    served_date date,
    details text,
    display_order integer NOT NULL,
    CONSTRAINT notice_service_method_pkey PRIMARY KEY (id),
    CONSTRAINT notice_service_method_notice_of_possession_id_fkey
        FOREIGN KEY (notice_of_possession_id) REFERENCES public.notice_of_possession (id)
);

CREATE INDEX idx_notice_service_method_notice_of_possession_id
    ON public.notice_service_method USING btree (notice_of_possession_id);

-- The arrears on the day notice was served, the day total_rent_arrears was worked out, and how the arrears
-- are proved: UPLOAD_STATEMENT or TABLE.
ALTER TABLE public.rent_arrears
    ADD COLUMN arrears_at_notice_date numeric(18,2),
    ADD COLUMN total_rent_arrears_date date,
    ADD COLUMN proof_type varchar(20);

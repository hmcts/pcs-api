-- Every way a notice was served, with the date and details of each. notice_of_possession keeps the one with
-- the earliest date in serving_method, notice_date and notice_details.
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

CREATE TABLE public.fee_register_cache (
    id              integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fee_type        varchar(64) NOT NULL,
    fee_code        varchar(32) NOT NULL,
    description     varchar(255),
    fee_amount      numeric(19,2) NOT NULL,
    fee_version     integer NOT NULL,
    last_refreshed  timestamp without time zone NOT NULL
);

CREATE UNIQUE INDEX fee_register_cache_lookup_key
    ON public.fee_register_cache (fee_type);

CREATE TABLE public.fee_payment_superseded_reference (
    id                          integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fee_payment_id              integer NOT NULL,
    service_request_reference   varchar(255) NOT NULL,
    fee_amount                  numeric(19,2),
    CONSTRAINT fee_payment_superseded_reference_fee_payment_id_fkey
        FOREIGN KEY (fee_payment_id) REFERENCES public.fee_payment (id)
);

CREATE UNIQUE INDEX fee_payment_superseded_reference_key
    ON public.fee_payment_superseded_reference (service_request_reference);

ALTER TABLE public.fee_payment
    ADD COLUMN replacement_pending boolean NOT NULL DEFAULT false,
    ADD COLUMN replacement_pending_since timestamp without time zone,
    ADD COLUMN paid_service_request_reference varchar(255),
    ADD COLUMN paid_amount numeric(19,2);


CREATE TABLE public.fee_register_cache (
    id              integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fee_type        varchar(64) NOT NULL,
    range_from      numeric(19,2),
    range_to        numeric(19,2),
    fee_code        varchar(32) NOT NULL,
    description     varchar(255),
    fee_amount      numeric(19,2) NOT NULL,
    fee_version     integer NOT NULL,
    last_refreshed  timestamp without time zone NOT NULL
);

CREATE UNIQUE INDEX fee_register_cache_lookup_key
    ON public.fee_register_cache (fee_type, range_from, range_to) NULLS NOT DISTINCT;
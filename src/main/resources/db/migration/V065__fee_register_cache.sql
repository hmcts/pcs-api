-- One row per flat fee type. Ranged counterclaim fees are not cached.
CREATE TABLE public.fee_register_cache (
    fee_type VARCHAR(50) NOT NULL,
    fee_code VARCHAR(50) NOT NULL,
    fee_amount NUMERIC(19, 2) NOT NULL,
    fee_version INTEGER NOT NULL,
    description VARCHAR(255),
    last_refreshed TIMESTAMP WITHOUT TIME ZONE NOT NULL,
    CONSTRAINT pk_fee_register_cache PRIMARY KEY (fee_type)
);

ALTER TABLE public.fee_payment
    ADD COLUMN previous_service_request_reference VARCHAR(255);

CREATE INDEX idx_fee_payment_previous_service_request_reference
    ON public.fee_payment USING btree (previous_service_request_reference);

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

-- Every bill replaced by a re-price. A late callback for any of them can still find the payment.
CREATE TABLE public.fee_payment_replaced_service_request (
    id INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    fee_payment_id INTEGER NOT NULL REFERENCES public.fee_payment (id),
    service_request_reference VARCHAR(255) NOT NULL,
    CONSTRAINT uq_fee_payment_replaced_service_request_reference UNIQUE (service_request_reference)
);

CREATE INDEX idx_fee_payment_replaced_service_request_fee_payment_id
    ON public.fee_payment_replaced_service_request (fee_payment_id);

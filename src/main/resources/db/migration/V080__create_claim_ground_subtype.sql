-- A claim ground can carry more than one sub-ground (secure/flexible ground 1 can be both
-- rent arrears and breach of tenancy), so sub-grounds move from a single column on
-- claim_ground into an associative table.
--
-- claim_ground.grounds_subtype_key is left in place: the release before this one still maps
-- it on ClaimGroundEntity, and its pods keep serving while this migration runs. It is dropped
-- in a later migration, once this release is live everywhere.
CREATE TABLE public.claim_ground_subtype
(
  claim_ground_id     UUID        NOT NULL
    CONSTRAINT claim_ground_subtype_claim_ground_id_fk REFERENCES public.claim_ground (id) ON DELETE CASCADE,
  grounds_subtype_key VARCHAR(64) NOT NULL
    CONSTRAINT claim_ground_subtype_grounds_subtype_key_fk REFERENCES public.ground_subtype (key),
  CONSTRAINT claim_ground_subtype_pkey PRIMARY KEY (claim_ground_id, grounds_subtype_key)
);

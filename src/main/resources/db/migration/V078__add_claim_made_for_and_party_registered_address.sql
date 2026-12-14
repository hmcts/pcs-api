-- Who a legal representative made the claim for, the name of their firm when the claim was made, and a client
-- claimant's registered address, which is kept apart from the party's address for service.
ALTER TABLE public.claim
    ADD COLUMN claim_made_for varchar(30),
    ADD COLUMN legal_rep_organisation_name varchar(255);

ALTER TABLE public.party
    ADD COLUMN registered_address_id integer,
    ADD CONSTRAINT party_registered_address_id_fkey
        FOREIGN KEY (registered_address_id) REFERENCES public.address (id);

CREATE INDEX idx_party_registered_address_id ON public.party (registered_address_id);

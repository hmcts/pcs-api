-- HDPI-9995 AC1: more local copies of MRD domains, in the same shape as the other reference-data tables
-- (see V064), so ReferenceDataSyncService can write them without per-table handling. active holds
-- CRD's active_flag as CRD sends it ('Y' / 'N').
--
-- claim_outcome_type, general_application_type and enforcement_type are seeded with the PCS (AAA3)
-- values agreed with MRD, because CRD does not return these categories yet and the domain tables need
-- the keys to exist before their new *_key columns (V066) can be backfilled. Once CRD returns a
-- category, the daily sync takes over its rows: it updates changed values and deactivates keys CRD no
-- longer sends.
--
-- track_type has no agreed values yet, so it starts empty.

CREATE TABLE public.claim_outcome_type
(
  key VARCHAR(64) CONSTRAINT claim_outcome_type_pk PRIMARY KEY,
  value_en VARCHAR(128),
  value_cy VARCHAR(128),
  lov_order INTEGER,
  parent_category VARCHAR(64),
  parent_key VARCHAR(64),
  active VARCHAR(1) NOT NULL,
  created_date TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_date TIMESTAMP WITHOUT TIME ZONE
);

CREATE TABLE public.general_application_type
(
  key VARCHAR(64) CONSTRAINT general_application_type_pk PRIMARY KEY,
  value_en VARCHAR(128),
  value_cy VARCHAR(128),
  lov_order INTEGER,
  parent_category VARCHAR(64),
  parent_key VARCHAR(64),
  active VARCHAR(1) NOT NULL,
  created_date TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_date TIMESTAMP WITHOUT TIME ZONE
);

CREATE TABLE public.enforcement_type
(
  key VARCHAR(64) CONSTRAINT enforcement_type_pk PRIMARY KEY,
  value_en VARCHAR(128),
  value_cy VARCHAR(128),
  lov_order INTEGER,
  parent_category VARCHAR(64),
  parent_key VARCHAR(64),
  active VARCHAR(1) NOT NULL,
  created_date TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_date TIMESTAMP WITHOUT TIME ZONE
);

CREATE TABLE public.track_type
(
  key VARCHAR(64) CONSTRAINT track_type_pk PRIMARY KEY,
  value_en VARCHAR(128),
  value_cy VARCHAR(128),
  lov_order INTEGER,
  parent_category VARCHAR(64),
  parent_key VARCHAR(64),
  active VARCHAR(1) NOT NULL,
  created_date TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_date TIMESTAMP WITHOUT TIME ZONE
);

INSERT INTO public.claim_outcome_type (key, value_en, lov_order, active)
VALUES ('AAA3-outright', 'Outright Possession Order', 1, 'Y'),
       ('AAA3-suspend', 'Suspended Possession Order', 2, 'Y'),
       ('AAA3-accelerated', 'Accelerated Possession Order', 3, 'Y'),
       ('AAA3-trespass', 'Trespass Possession Order', 4, 'Y'),
       ('AAA3-struck-out', 'Case Struck Out', 5, 'Y'),
       ('AAA3-withdrawn', 'Claim Withdrawn', 6, 'Y');

INSERT INTO public.general_application_type (key, value_en, lov_order, active)
VALUES ('ga-suspend', 'Application to Suspend', 1, 'Y'),
       ('ga-adjourn', 'Application to Adjourn', 2, 'Y'),
       ('ga-set-aside', 'Application to Set Aside', 3, 'Y'),
       ('ga-transfer-hc', 'Transfer Enforcement to High Court', 4, 'Y'),
       ('ga-other', 'Other', 5, 'Y');

INSERT INTO public.enforcement_type (key, value_en, lov_order, active)
VALUES ('warr-possession', 'Warrant of Possession', 1, 'Y'),
       ('writ-possession', 'Writ of Possession', 2, 'Y'),
       ('warr-restitution', 'Warrant of Restitution', 3, 'Y'),
       ('writ-restitution', 'Writ of Restitution', 4, 'Y'),
       ('writ-possession-mort', 'Writ of Possession (Mortgage)', 5, 'Y'),
       ('writ-possession-tres', 'Writ of Possession (Trespass)', 6, 'Y');

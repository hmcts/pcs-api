CREATE TABLE public.claim_outcome_type
(
  key VARCHAR(64) CONSTRAINT claim_outcome_type_pk PRIMARY KEY,
  value_en VARCHAR(128),
  value_cy VARCHAR(128),
  parent_category VARCHAR(64),
  parent_key VARCHAR(64),
  lov_order INTEGER,
  active YES_NO NOT NULL,
  created_date TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_date TIMESTAMP WITHOUT TIME ZONE
);

CREATE TABLE public.general_application_type
(
  key VARCHAR(64) CONSTRAINT general_application_type_pk PRIMARY KEY,
  value_en VARCHAR(128),
  value_cy VARCHAR(128),
  parent_category VARCHAR(64),
  parent_key VARCHAR(64),
  lov_order INTEGER,
  active YES_NO NOT NULL,
  created_date TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_date TIMESTAMP WITHOUT TIME ZONE
);

CREATE TABLE public.enforcement_type
(
  key VARCHAR(64) CONSTRAINT enforcement_type_pk PRIMARY KEY,
  value_en VARCHAR(128),
  value_cy VARCHAR(128),
  parent_category VARCHAR(64),
  parent_key VARCHAR(64),
  lov_order INTEGER,
  active YES_NO NOT NULL,
  created_date TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_date TIMESTAMP WITHOUT TIME ZONE
);

CREATE TABLE public.track_type
(
  key VARCHAR(64) CONSTRAINT track_type_pk PRIMARY KEY,
  value_en VARCHAR(128),
  value_cy VARCHAR(128),
  parent_category VARCHAR(64),
  parent_key VARCHAR(64),
  lov_order INTEGER,
  active YES_NO NOT NULL,
  created_date TIMESTAMP WITHOUT TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP,
  last_modified_date TIMESTAMP WITHOUT TIME ZONE
);

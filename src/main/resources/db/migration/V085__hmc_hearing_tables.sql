-- Hearings requested through HMC are stored in the existing hearing table (the model's case_hearing, see V039),
-- with what was requested, and what List Assist scheduled, in tables that hang off it. They are filled from
-- HMC's GET /hearing/{id} reply each time HMC says the hearing has changed.

-- A hearing from HMC has no notice wording or notice decision, and no date until it is listed.
ALTER TABLE public.hearing
  ALTER COLUMN type DROP NOT NULL,
  ALTER COLUMN notice_wording DROP NOT NULL,
  ALTER COLUMN hearing_date DROP NOT NULL,
  ALTER COLUMN date DROP NOT NULL,
  ALTER COLUMN duration_hours DROP NOT NULL,
  ALTER COLUMN duration_minutes DROP NOT NULL,
  ALTER COLUMN issue_notice DROP NOT NULL,
  ALTER COLUMN notice_issued DROP NOT NULL,
  ADD COLUMN hmc_hearing_id VARCHAR(60) CONSTRAINT case_hearing_hmc_hearing_id_uk UNIQUE,
  ADD COLUMN hmc_hearing_status VARCHAR(64),
  ADD COLUMN pcs_hearing_status VARCHAR(64),
  -- Hearings made in PCS still need every one of these.
  ADD CONSTRAINT case_hearing_pcs_hearing_fields_ck CHECK (
    hmc_hearing_id IS NOT NULL
    OR (type IS NOT NULL AND notice_wording IS NOT NULL AND hearing_date IS NOT NULL AND date IS NOT NULL
      AND duration_hours IS NOT NULL AND duration_minutes IS NOT NULL AND issue_notice IS NOT NULL
      AND notice_issued IS NOT NULL));

-- What was asked for, one row per version of the request: HMC raises the version each time it is amended.
-- HMC's hearing window is either a date range or a date and time the hearing must start, so it takes three columns.
CREATE TABLE public.hearing_requirements
(
  hearing_requirements_id UUID CONSTRAINT hearing_requirements_pk PRIMARY KEY,
  case_hearing_id INTEGER NOT NULL
    CONSTRAINT hearing_requirements_case_hearing_fk REFERENCES public.hearing (id) ON DELETE CASCADE,
  hmc_hearing_request_version INTEGER NOT NULL,
  is_auto_list_flag BOOLEAN,
  hearing_source VARCHAR(64),
  hearing_type_key VARCHAR(64) NOT NULL
    CONSTRAINT hearing_requirements_hearing_type_fk REFERENCES public.hearing_type (key),
  hearing_priority_key VARCHAR(64) NOT NULL
    CONSTRAINT hearing_requirements_hearing_priority_fk REFERENCES public.hearing_priority (key),
  is_hearing_in_welsh_flag BOOLEAN,
  hearing_window_start_date DATE,
  hearing_window_end_date DATE,
  hearing_window_first_datetime TIMESTAMP WITHOUT TIME ZONE,
  duration_minutes INTEGER,
  listing_comments TEXT,
  number_of_physical_attendees INTEGER,
  is_private_hearing_required_flag BOOLEAN,
  additional_security_req_flag BOOLEAN,
  interpreter_booking_required_flag BOOLEAN,
  is_linked_hearing BOOLEAN,
  CONSTRAINT hearing_requirements_version_uk UNIQUE (case_hearing_id, hmc_hearing_request_version)
);

-- The hearing-level channels requested (in person, video, ...): none, one or several per request version.
CREATE TABLE public.hearing_channel_requirements
(
  hearing_requirements_id UUID NOT NULL
    CONSTRAINT hearing_channel_requirements_hearing_requirements_fk
      REFERENCES public.hearing_requirements (hearing_requirements_id) ON DELETE CASCADE,
  hearing_channel_key VARCHAR(64) NOT NULL
    CONSTRAINT hearing_channel_requirements_hearing_channel_fk REFERENCES public.hearing_channel (key),
  CONSTRAINT hearing_channel_requirements_pk PRIMARY KEY (hearing_requirements_id, hearing_channel_key)
);

-- What List Assist scheduled, as opposed to what was asked for: a new version each time the listing changes.
-- hearing_response_id and listing_case_status_key have no foreign key: the hearing_response and case_status tables
-- are not in this version of the model.
CREATE TABLE public.planned_hearing
(
  planned_hearing_id UUID CONSTRAINT planned_hearing_pk PRIMARY KEY,
  case_hearing_id INTEGER NOT NULL
    CONSTRAINT planned_hearing_case_hearing_fk REFERENCES public.hearing (id) ON DELETE CASCADE,
  pcs_planned_hearing_version INTEGER NOT NULL,
  hearing_response_id UUID,
  listing_status_key VARCHAR(64)
    CONSTRAINT planned_hearing_listing_status_fk REFERENCES public.listing_status (key),
  listing_case_status_key VARCHAR(64),
  send_amend_notification_flag BOOLEAN,
  is_integrated_flag BOOLEAN,
  planned_hearing_cancellation_reason_key VARCHAR(64)
    CONSTRAINT planned_hearing_cancellation_reason_fk REFERENCES public.case_management_cancellation_reason (key),
  planned_hearing_cancellation_datetime TIMESTAMP WITHOUT TIME ZONE,
  CONSTRAINT planned_hearing_version_uk UNIQUE (case_hearing_id, pcs_planned_hearing_version)
);

-- One row per day of the planned hearing. Times are UTC, as HMC sends them. The venue is HMC's venue ID (an ePIMS
-- ID), which has no reference table to point at. HMC lets a day have no times or venue, so none are required here.
CREATE TABLE public.planned_hearing_schedule
(
  planned_hearing_schedule_id UUID CONSTRAINT planned_hearing_schedule_pk PRIMARY KEY,
  planned_hearing_id UUID NOT NULL
    CONSTRAINT planned_hearing_schedule_planned_hearing_fk
      REFERENCES public.planned_hearing (planned_hearing_id) ON DELETE CASCADE,
  planned_start_datetime TIMESTAMP WITHOUT TIME ZONE,
  planned_end_datetime TIMESTAMP WITHOUT TIME ZONE,
  planned_duration_minutes INTEGER,
  planned_hearing_venue_key VARCHAR(64),
  planned_hearing_room_key VARCHAR(64)
);

CREATE INDEX idx_planned_hearing_schedule_planned_hearing_id
  ON public.planned_hearing_schedule (planned_hearing_id);

-- How each party attends each planned hearing day (in person, video, ...), as List Assist planned it.
CREATE TABLE public.planned_hearing_party
(
  planned_hearing_party_id UUID CONSTRAINT planned_hearing_party_pk PRIMARY KEY,
  planned_hearing_schedule_id UUID NOT NULL
    CONSTRAINT planned_hearing_party_planned_hearing_schedule_fk
      REFERENCES public.planned_hearing_schedule (planned_hearing_schedule_id) ON DELETE CASCADE,
  hearing_party_id INTEGER NOT NULL
    CONSTRAINT planned_hearing_party_hearing_party_fk REFERENCES public.hearing_party (id) ON DELETE CASCADE,
  planned_subchannel_key VARCHAR(64) NOT NULL
    CONSTRAINT planned_hearing_party_hearing_subchannel_fk REFERENCES public.hearing_subchannel (key),
  CONSTRAINT planned_hearing_party_uk UNIQUE (planned_hearing_schedule_id, hearing_party_id)
);

CREATE INDEX idx_planned_hearing_party_hearing_party_id ON public.planned_hearing_party (hearing_party_id);

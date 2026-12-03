-- Each state of a hearing's details, written when the hearing is added and each time it is edited. An amendment's
-- original and amended values are the versions either side of it.
CREATE TABLE public.hearing_version
(
  id INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  hearing_id INTEGER NOT NULL REFERENCES public.hearing (id) ON DELETE CASCADE,
  -- No user for the first version of a hearing that existed before versions were kept.
  user_id INTEGER REFERENCES public.user_name (id),
  recorded_at TIMESTAMP WITH TIME ZONE NOT NULL,
  -- Why staff amended the hearing. None for a hearing's first version.
  change_reason_key VARCHAR(64) REFERENCES public.change_reasons (key),
  type VARCHAR(60) NOT NULL,
  other_hearing_type VARCHAR(100),
  notice_wording VARCHAR(60) NOT NULL,
  hearing_date TIMESTAMP NOT NULL,
  duration_days INTEGER NOT NULL,
  duration_hours INTEGER NOT NULL,
  duration_minutes INTEGER NOT NULL,
  notes VARCHAR(500),
  issue_notice YES_NO NOT NULL,
  is_without_notice YES_NO,
  additional_information VARCHAR(500)
);

CREATE INDEX idx_hearing_version_hearing_id ON public.hearing_version (hearing_id);

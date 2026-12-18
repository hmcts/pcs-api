-- Access code attempts per IDAM user, so POST /cases/{caseReference}/validate-access-code can limit guessing.
-- One row per user: attempts counts the rejections (and attempts still running) since window_start.
CREATE TABLE public.access_code_attempt (
  idam_user_id TEXT NOT NULL,
  window_start TIMESTAMP WITH TIME ZONE NOT NULL,
  attempts INTEGER NOT NULL
);

ALTER TABLE ONLY public.access_code_attempt
  ADD CONSTRAINT access_code_attempt_pkey PRIMARY KEY (idam_user_id);

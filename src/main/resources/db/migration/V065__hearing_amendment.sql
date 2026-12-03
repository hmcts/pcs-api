-- Each amendment staff make to a hearing: who made it, when, the reason they gave and the details it changed.
CREATE TABLE public.hearing_amendment
(
  id INTEGER GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  hearing_id INTEGER NOT NULL REFERENCES public.hearing (id) ON DELETE CASCADE,
  change_reason_key VARCHAR(64) NOT NULL REFERENCES public.change_reasons (key),
  reason VARCHAR(128) NOT NULL,
  amended_by VARCHAR(255) NOT NULL,
  amended_at TIMESTAMP WITH TIME ZONE NOT NULL,
  changes JSONB NOT NULL
);

CREATE INDEX idx_hearing_amendment_hearing_id ON public.hearing_amendment (hearing_id);

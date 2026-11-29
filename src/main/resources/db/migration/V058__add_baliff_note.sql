CREATE TABLE public.bailiff_note (
  id                 INTEGER                                            NOT NULL GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
  enf_application_id UUID REFERENCES public.enf_application (id)        NOT NULL,
  user_id            INTEGER REFERENCES public.user_name (id)           NOT NULL,
  created_on         TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
  note               TEXT                                               NOT NULL
);

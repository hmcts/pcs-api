ALTER TABLE public.enf_warrant
  ADD COLUMN warrant_number VARCHAR(30),
  ADD CONSTRAINT unique_enf_warrant_number UNIQUE (warrant_number);

ALTER TABLE public.enf_writ
  ADD COLUMN writ_number VARCHAR(30),
  ADD CONSTRAINT unique_enf_writ_number UNIQUE (writ_number);

/*
 Generates a unique ID for a Warrant or a Writ, which is formed of:
  - a leading digit to distinguish the range from PCOL and Caseman numbers
  - a single character to distinguish between warrants and writs
  - a unique 8 digit random number, which may have leading zeroes
 */
CREATE FUNCTION GenerateWarrantOrWritNumber(leadingDigit CHARACTER(1), typeLetter CHARACTER(1))
  RETURNS VARCHAR(10)
  LANGUAGE plpgsql
AS $$
DECLARE
  random_digits VARCHAR(8);
  candidate_number VARCHAR(10);
BEGIN
  /* Limit to 1000 attempts as a failsafe */
  FOR i IN 1..1000
    LOOP
      /* Generate the random digits part between 00000001 and 99999999 */
      random_digits := to_char(floor(random() * 99999998) + 1, 'FM00000000');
      candidate_number := concat(leadingDigit, typeLetter, random_digits);
      IF
        NOT EXISTS (SELECT 1 FROM enf_warrant WHERE enf_warrant.warrant_number = candidate_number)
        AND
        NOT EXISTS (SELECT 1 FROM enf_writ WHERE enf_writ.writ_number = candidate_number)
      THEN
        RETURN candidate_number;
      END IF;
    END LOOP;
  RAISE 'Unable to generate unique warrant/writ number';
END;
$$;

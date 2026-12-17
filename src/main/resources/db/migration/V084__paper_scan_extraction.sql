CREATE TABLE paper_scan (
  id UUID NOT NULL PRIMARY KEY,
  case_id UUID NOT NULL UNIQUE REFERENCES pcs_case(id) ON DELETE CASCADE,
  document_id UUID NOT NULL REFERENCES document(id),
  version INTEGER NOT NULL DEFAULT 0,
  status TEXT NOT NULL,
  operation_location TEXT,
  model_id TEXT,
  failure_reason TEXT,
  extracted_at TIMESTAMP WITH TIME ZONE,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE paper_scan_field (
  id UUID NOT NULL PRIMARY KEY,
  paper_scan_id UUID NOT NULL REFERENCES paper_scan(id) ON DELETE CASCADE,
  field_key TEXT NOT NULL,
  printed_label TEXT,
  extracted_text TEXT,
  confidence DOUBLE PRECISION,
  page_number INTEGER,
  outcome TEXT NOT NULL,
  CONSTRAINT paper_scan_field_unique_key UNIQUE (paper_scan_id, field_key)
);

CREATE INDEX idx_paper_scan_field_paper_scan_id ON paper_scan_field (paper_scan_id);

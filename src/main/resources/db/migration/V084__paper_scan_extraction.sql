CREATE TABLE paper_scan (
  id UUID NOT NULL PRIMARY KEY,
  created_by TEXT NOT NULL,
  case_id UUID UNIQUE REFERENCES pcs_case(id) ON DELETE CASCADE,
  document_id UUID NOT NULL,
  document_url TEXT NOT NULL,
  document_binary_url TEXT NOT NULL,
  document_file_name TEXT,
  document_hash_token TEXT,
  version INTEGER NOT NULL DEFAULT 0,
  status TEXT NOT NULL,
  operation_location TEXT,
  model_id TEXT,
  failure_reason TEXT,
  submitted_at TIMESTAMP WITH TIME ZONE,
  pages JSONB,
  answers JSONB,
  extracted_at TIMESTAMP WITH TIME ZONE,
  created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE UNIQUE INDEX idx_paper_scan_document_id ON paper_scan (document_id);

CREATE INDEX idx_paper_scan_created_at ON paper_scan (created_at);

CREATE TABLE paper_scan_field (
  id UUID NOT NULL PRIMARY KEY,
  paper_scan_id UUID NOT NULL REFERENCES paper_scan(id) ON DELETE CASCADE,
  field_key TEXT NOT NULL,
  printed_label TEXT,
  extracted_text TEXT,
  confidence DOUBLE PRECISION,
  page_number INTEGER,
  regions JSONB,
  outcome TEXT NOT NULL,
  CONSTRAINT paper_scan_field_unique_key UNIQUE (paper_scan_id, field_key)
);

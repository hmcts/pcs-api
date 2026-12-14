-- Documents saved without their DM Store id (counterclaim attachments, party uploads and others) were left out of
-- the case bundle, which includes only documents with one. Take it from the document URL, as saving now does.
UPDATE document
SET document_id = substring(url FROM '/documents/([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})')::uuid
WHERE document_id IS NULL
  AND url ~ '/documents/[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}';

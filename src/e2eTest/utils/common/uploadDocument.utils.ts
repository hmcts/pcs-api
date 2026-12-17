import fs from 'fs';
import path from 'path';

// eslint-disable-next-line import/no-named-as-default
import Axios from 'axios';

const INPUT_FILES_DIR = path.join(__dirname, '../../data/inputFiles');

const UPLOAD_ATTEMPTS = 3;
const UPLOAD_RETRY_DELAY_MS = 2_000;

const MIME_TYPES: Record<string, string> = {
  '.pdf': 'application/pdf',
  '.png': 'image/png',
  '.jpg': 'image/jpeg',
  '.docx': 'application/vnd.openxmlformats-officedocument.wordprocessingml.document',
  '.xlsx': 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet',
  '.ppt': 'application/vnd.ms-powerpoint',
};

/** A CCD `Document` value as it appears inside a case payload. */
export interface CcdDocument {
  document_url: string;
  document_binary_url: string;
  document_filename: string;
}

/**
 * Marks a document in a payload that is uploaded when the payload is sent. The
 * filename stays real, so checks that read it from the payload still match.
 */
const PENDING_UPLOAD_PREFIX = 'pending-test-upload:';

const mimeTypeFor = (fileName: string): string =>
  MIME_TYPES[path.extname(fileName).toLowerCase()] ?? 'application/octet-stream';

/**
 * Uploads one fixture file to CDAM.
 *
 * CDAM authenticates the user (IDAM bearer) *and* the calling microservice (S2S),
 * and `service_config.json` pins `pcs_api` to jurisdiction `PCS` -- a different
 * jurisdiction is a 403, not a warning. `caseTypeId` follows CASE_TYPE_ID so that
 * suffixed preview / staging case types work.
 */
export async function uploadTestDocument(fileName: string): Promise<CcdDocument> {
  const filePath = path.join(INPUT_FILES_DIR, fileName);
  if (!fs.existsSync(filePath)) {
    throw new Error(`Test document '${fileName}' not found in ${INPUT_FILES_DIR}`);
  }

  const formData = new FormData();
  formData.append('files', new Blob([fs.readFileSync(filePath)], { type: mimeTypeFor(fileName) }), fileName);
  formData.append('classification', 'PUBLIC');
  formData.append('caseTypeId', process.env.CASE_TYPE_ID ?? 'PCS');
  formData.append('jurisdictionId', 'PCS');

  let lastError: unknown;
  for (let attempt = 1; attempt <= UPLOAD_ATTEMPTS; attempt++) {
    try {
      const response = await Axios.post(`${process.env.CDAM_URL}/cases/documents`, formData, {
        timeout: 30_000,
        headers: {
          Authorization: `Bearer ${process.env.BEARER_TOKEN}`,
          ServiceAuthorization: `Bearer ${process.env.SERVICE_AUTH_TOKEN}`,
        },
      });

      const document = response.data?.documents?.[0];
      const selfHref = document?._links?.self?.href;
      const binaryHref = document?._links?.binary?.href;
      if (!selfHref || !binaryHref) {
        throw new Error(`CDAM returned no document links for '${fileName}'`);
      }

      return {
        document_url: selfHref,
        document_binary_url: binaryHref,
        document_filename: document.originalDocumentName ?? fileName,
      };
    } catch (error: unknown) {
      lastError = error;
      if (attempt < UPLOAD_ATTEMPTS) {
        await new Promise(resolve => setTimeout(resolve, UPLOAD_RETRY_DELAY_MS));
      }
    }
  }

  const status = Axios.isAxiosError(lastError) ? lastError.response?.status : undefined;
  const body = Axios.isAxiosError(lastError) ? JSON.stringify(lastError.response?.data) : String(lastError);
  throw new Error(`CDAM upload failed for '${fileName}'${status ? ` with status ${status}` : ''}: ${body}`);
}

/**
 * A document for a case payload. Each one becomes its own DM Store upload when
 * the payload is sent ({@link withUploadedTestDocuments}): pcs-api records each
 * DM Store file once, so cases and collections can't share a file.
 */
export function testDocument(file: string): CcdDocument {
  if (!fs.existsSync(path.join(INPUT_FILES_DIR, file))) {
    throw new Error(`Test document '${file}' not found in ${INPUT_FILES_DIR}`);
  }
  return {
    document_url: `${PENDING_UPLOAD_PREFIX}${file}`,
    document_binary_url: `${PENDING_UPLOAD_PREFIX}${file}/binary`,
    document_filename: file,
  };
}

/** A {@link testDocument} wrapped as a CCD collection item. */
export const testDocumentListValue = (file: string): { value: CcdDocument } => ({
  value: testDocument(file),
});

const isPendingUpload = (value: unknown): value is CcdDocument =>
  typeof (value as CcdDocument | null)?.document_url === 'string'
  && (value as CcdDocument).document_url.startsWith(PENDING_UPLOAD_PREFIX);

/**
 * A copy of the payload with every {@link testDocument} in it uploaded, each
 * separately and in parallel. Call it once per send: sending the same payload
 * again uploads new files. The payload itself is left unchanged.
 */
export async function withUploadedTestDocuments<T>(payload: T): Promise<T> {
  const uploads: Promise<void>[] = [];

  const copy = (value: unknown): unknown => {
    if (isPendingUpload(value)) {
      const document = { ...value };
      uploads.push(uploadTestDocument(value.document_filename).then(uploaded => {
        Object.assign(document, uploaded);
      }));
      return document;
    }
    if (Array.isArray(value)) {
      return value.map(copy);
    }
    if (value !== null && typeof value === 'object' && Object.getPrototypeOf(value) === Object.prototype) {
      return Object.fromEntries(Object.entries(value).map(([key, item]) => [key, copy(item)]));
    }
    return value;
  };

  const result = copy(payload) as T;
  await Promise.all(uploads);
  return result;
}

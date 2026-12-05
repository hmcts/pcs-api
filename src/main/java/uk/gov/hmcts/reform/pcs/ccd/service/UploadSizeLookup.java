package uk.gov.hmcts.reform.pcs.ccd.service;

import uk.gov.hmcts.ccd.sdk.type.Document;

import java.util.OptionalLong;

/** An uploaded document's size as stored; empty when it cannot be found out, so the upload is not blocked. */
@FunctionalInterface
public interface UploadSizeLookup {

    OptionalLong sizeOf(Document document);
}

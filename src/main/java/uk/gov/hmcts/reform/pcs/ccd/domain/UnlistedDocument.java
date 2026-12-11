package uk.gov.hmcts.reform.pcs.ccd.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;

/**
 * A document CDAM serves to whoever can read the case field it is in, but case file view does not list. CDAM asks the
 * data store, which looks for the document's {@code document_url} anywhere in the case data the user can read; case
 * file view lists only fields of type Document, and this one is text. The URL must be set: the data store fails on a
 * null or short one.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class UnlistedDocument {

    @JsonProperty("document_url")
    @CCD(label = "Document URL")
    private String documentUrl;
}

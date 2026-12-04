package uk.gov.hmcts.reform.pcs.ccd.domain;

import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.DynamicRadioList;

/** The Welsh Language Unit's Welsh version of an order or hearing notice held for it, and which one it translates. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WelshTranslationUpload {

    @CCD(ignore = true)
    private static final String PREFIX = "welshUpload";

    @CCD(label = "Which document have you translated?", typeOverride = DynamicRadioList)
    @JsonProperty(PREFIX + "_Original")
    private DynamicStringList original;

    @CCD(label = "Upload the Welsh version")
    @JsonProperty(PREFIX + "_Translation")
    private Document translation;
}

package uk.gov.hmcts.reform.pcs.ccd.domain.releasepack;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.DynamicMultiSelectList;

/**
 * One pack being released and who it goes to.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReleasePackRecipients {

    @CCD(searchable = false)
    private String packCode;

    @CCD(label = "Pack", searchable = false)
    private String packName;

    @CCD(label = "Recipients", typeOverride = DynamicMultiSelectList, searchable = false)
    private DynamicMultiSelectStringList recipients;
}

package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;

import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;

/**
 * The claimant's other information. For now only the Wales checklist of documents uploaded; the other information
 * story adds its own answers here.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimOtherInformation {

    // Wales only: the documents the claimant says they have uploaded. Content TBC with the designer (HDPI-10550).
    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "UploadedDocumentChecklistType")
    private Set<UploadedDocumentChecklistType> uploadedDocumentChecklist;

}

package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.UploadedDocumentChecklistType;

import java.util.List;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimOtherInformation {

    private List<ListValue<Document>> otherDocuments;

    // Wales only: the documents the claimant says they have uploaded. Content TBC with the designer (HDPI-10550).
    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "UploadedDocumentChecklistType")
    private Set<UploadedDocumentChecklistType> uploadedDocumentChecklist;

    private VerticalYesNo hasOtherReasons;

    @CCD(typeOverride = TextArea)
    private String otherReasonsDetail;

    private VerticalYesNo generalApplicationIntent;

}

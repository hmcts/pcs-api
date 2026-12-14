package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;

import java.util.List;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

@SuperBuilder(toBuilder = true)
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@NoArgsConstructor
public class CitizenClaimNotice extends CitizenClaimServiceMethodDetails {

    private VerticalYesNo noticeServed;

    @CCD(typeOverride = TextArea)
    private String noNoticeReason;

    private CitizenClaimNoticeType noticeType;

    private String noticeTypeOther;

    // Wales only: the type of notice served, typed in (for example Form RHW20) instead of chosen from noticeType
    private String walesNoticeType;

    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "CitizenClaimNoticeMethod")
    private Set<CitizenClaimNoticeMethod> noticeMethods;

    private VerticalYesNo noticeAvailable;

    @CCD(typeOverride = TextArea)
    private String noticeUnavailableReason;

    private List<ListValue<Document>> noticeDocuments;

}

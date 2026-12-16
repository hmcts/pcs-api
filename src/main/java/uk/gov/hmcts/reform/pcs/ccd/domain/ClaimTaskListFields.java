package uk.gov.hmcts.reform.pcs.ccd.domain;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;

/**
 * What the Next steps tab needs to draw the make a claim task list from fixed labels: whether to show it, which
 * intro, and for each section its status and the page its link enters. A section's fields are named after its ID,
 * for example {@code aboutYouStatus} and {@code aboutYouEntryPage}. They are grouped so the case data class stays
 * within the JVM's constructor parameter limit; each is still its own case field.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
public class ClaimTaskListFields {

    @CCD(searchable = false)
    private YesOrNo claimTaskListShown;

    @CCD(searchable = false)
    private YesOrNo claimTaskListResuming;

    @CCD(searchable = false)
    private String aboutYouStatus;
    @CCD(searchable = false)
    private String aboutYouEntryPage;

    @CCD(searchable = false)
    private String defendantsStatus;
    @CCD(searchable = false)
    private String defendantsEntryPage;

    @CCD(searchable = false)
    private String tenancyAndGroundsStatus;
    @CCD(searchable = false)
    private String tenancyAndGroundsEntryPage;

    @CCD(searchable = false)
    private String noticeStatus;
    @CCD(searchable = false)
    private String noticeEntryPage;

    @CCD(searchable = false)
    private String rentArrearsStatus;
    @CCD(searchable = false)
    private String rentArrearsEntryPage;

    @CCD(searchable = false)
    private String circumstancesStatus;
    @CCD(searchable = false)
    private String circumstancesEntryPage;

    @CCD(searchable = false)
    private String uploadDocumentsStatus;
    @CCD(searchable = false)
    private String uploadDocumentsEntryPage;

    @CCD(searchable = false)
    private String checkAndSubmitStatus;
    @CCD(searchable = false)
    private String checkAndSubmitEntryPage;
}

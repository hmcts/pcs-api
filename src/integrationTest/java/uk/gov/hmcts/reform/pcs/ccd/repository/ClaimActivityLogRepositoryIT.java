package uk.gov.hmcts.reform.pcs.ccd.repository;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import static org.assertj.core.api.Assertions.assertThat;

@PcsCcdEventTest
@Transactional
@DisplayName("Hearing notices issued for HMC hearings")
class ClaimActivityLogRepositoryIT extends AbstractPostgresContainerIT {

    private static final String HMC_HEARING_ID = "2000000123";
    // As the audit row stores HMC's received time
    private static final String RECEIVED_JSON = "2026-12-18T10:58:03.123456";

    @Autowired
    private ClaimActivityLogRepository claimActivityLogRepository;

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Test
    @DisplayName("finds the hearing's first notice on the case, whatever request version or listing it was for")
    void findsTheHearingsFirstNotice() {
        PcsCaseEntity pcsCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                           .caseReference(1234567890123456L).build());
        claimActivityLogRepository.save(row(pcsCase, ClaimActivityStatus.SUCCESS, issued(HMC_HEARING_ID, 1)));

        assertThat(claimActivityLogRepository.existsHearingNoticeIssued(pcsCase.getId(), HMC_HEARING_ID)).isTrue();
    }

    @Test
    @DisplayName("finds no notice for another hearing or on another case")
    void findsNoNoticeForAnotherHearingOrCase() {
        PcsCaseEntity pcsCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                           .caseReference(1234567890123456L).build());
        final PcsCaseEntity otherCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                                   .caseReference(6543210987654321L).build());
        claimActivityLogRepository.save(row(pcsCase, ClaimActivityStatus.SUCCESS, issued("2000000999", 2)));
        claimActivityLogRepository.save(row(otherCase, ClaimActivityStatus.SUCCESS, issued(HMC_HEARING_ID, 2)));

        assertThat(claimActivityLogRepository.existsHearingNoticeIssued(pcsCase.getId(), HMC_HEARING_ID)).isFalse();
    }

    @Test
    @DisplayName("finds no notice from a failure row or a row about another document")
    void findsNoNoticeFromFailureOrOtherDocumentRows() {
        PcsCaseEntity pcsCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                           .caseReference(1234567890123456L).build());
        claimActivityLogRepository.save(row(pcsCase, ClaimActivityStatus.FAILURE, issued(HMC_HEARING_ID, 2)));
        claimActivityLogRepository.save(row(pcsCase, ClaimActivityStatus.SUCCESS, null));

        assertThat(claimActivityLogRepository.existsHearingNoticeIssued(pcsCase.getId(), HMC_HEARING_ID)).isFalse();
    }

    @Test
    @DisplayName("finds the case's latest HMC hearing notice number from its successful notice rows")
    void findsLatestHearingNoticeNumber() {
        PcsCaseEntity pcsCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                           .caseReference(1234567890123456L).build());
        final PcsCaseEntity otherCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                                   .caseReference(6543210987654321L).build());
        claimActivityLogRepository.save(row(pcsCase, ClaimActivityStatus.SUCCESS, issued(HMC_HEARING_ID, 1, 2)));
        claimActivityLogRepository.save(row(pcsCase, ClaimActivityStatus.SUCCESS, issued(HMC_HEARING_ID, 2, 4)));
        claimActivityLogRepository.save(row(pcsCase, ClaimActivityStatus.FAILURE, issued(HMC_HEARING_ID, 3, 7)));
        claimActivityLogRepository.save(row(pcsCase, ClaimActivityStatus.SUCCESS, null));
        claimActivityLogRepository.save(row(otherCase, ClaimActivityStatus.SUCCESS, issued(HMC_HEARING_ID, 1, 9)));

        assertThat(claimActivityLogRepository.findLatestHearingNoticeNumber(pcsCase.getId())).isEqualTo(4);
    }

    @Test
    @DisplayName("finds no HMC hearing notice number for a case with no notice yet")
    void findsNoHearingNoticeNumberForCaseWithoutNotices() {
        PcsCaseEntity pcsCase = pcsCaseRepository.save(PcsCaseEntity.builder()
                                                           .caseReference(1234567890123456L).build());

        assertThat(claimActivityLogRepository.findLatestHearingNoticeNumber(pcsCase.getId())).isNull();
    }

    private static ClaimActivityLogEntity row(PcsCaseEntity pcsCase, ClaimActivityStatus status, String details) {
        return ClaimActivityLogEntity.builder()
            .pcsCase(pcsCase)
            .activityType(ClaimActivityType.DOCUMENTS_CREATED)
            .status(status)
            .details(details)
            .build();
    }

    private static String issued(String hmcHearingId, int requestVersion) {
        return issued(hmcHearingId, requestVersion, 1);
    }

    private static String issued(String hmcHearingId, int requestVersion, int noticeNumber) {
        return """
            {"hmcHearingId":"%s","requestVersion":%d,"receivedDateTime":"%s","noticeNumber":%d,\
            "documentName":"Hearing Notice %d","deliveryMethod":"CASE_FILE_VIEW"}"""
            .formatted(hmcHearingId, requestVersion, RECEIVED_JSON, noticeNumber, noticeNumber);
    }
}

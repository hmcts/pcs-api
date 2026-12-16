package uk.gov.hmcts.reform.pcs.ccd.repository;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.NoticeOfPossessionService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

@PcsCcdEventTest
@Transactional
@DisplayName("A private landlord's notice service methods")
class NoticeServiceMethodPersistenceIT extends AbstractPostgresContainerIT {

    @Autowired
    private PcsCaseRepository pcsCaseRepository;

    @Autowired
    private NoticeOfPossessionService noticeOfPossessionService;

    @Autowired
    private EntityManager entityManager;

    @Test
    @DisplayName("are stored in order with the earliest written to the notice of possession")
    void storesEveryMethodAndTheEarliestAsTheNoticeDate() {
        PCSCase pcsCase = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(NoticeServedDetails.builder()
                                     .serviceMethods(EnumSet.of(NoticeServiceMethod.EMAIL,
                                                                NoticeServiceMethod.FIRST_CLASS_POST))
                                     .emailAddress("tenant@example.com")
                                     .emailSentDate(LocalDate.of(2026, 3, 3))
                                     .postedDate(LocalDate.of(2026, 3, 1))
                                     .privateLandlordAbleToUploadDocument(VerticalYesNo.YES)
                                     .build())
            .build();

        PcsCaseEntity caseEntity = new PcsCaseEntity();
        caseEntity.setCaseReference(1781000000000801L);
        ClaimEntity claim = ClaimEntity.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).build();
        caseEntity.addClaim(claim);
        claim.setNoticeOfPossession(noticeOfPossessionService.createNoticeOfPossessionEntity(pcsCase));
        pcsCaseRepository.save(caseEntity);
        entityManager.flush();
        entityManager.clear();

        NoticeOfPossessionEntity notice = pcsCaseRepository.findByCaseReference(1781000000000801L)
            .orElseThrow()
            .getClaims().getFirst()
            .getNoticeOfPossession();

        assertThat(notice.getServingMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(notice.getNoticeDate()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(notice.getServiceMethods())
            .extracting(NoticeServiceMethodEntity::getMethod, NoticeServiceMethodEntity::getServedDate,
                        NoticeServiceMethodEntity::getDetails)
            .containsExactly(
                tuple(NoticeServiceMethod.FIRST_CLASS_POST, LocalDate.of(2026, 3, 1), null),
                tuple(NoticeServiceMethod.EMAIL, LocalDate.of(2026, 3, 3), "tenant@example.com"));
    }
}

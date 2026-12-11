package uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.RentArrearsTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.view.NoticeOfPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentArrearsView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentDetailsView;
import uk.gov.hmcts.reform.pcs.ccd.view.TenancyLicenceView;
import uk.gov.hmcts.reform.pcs.ccd.view.UploadTimestampProvider;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.RentArrearsTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

class ClaimantProvidedCaseFieldsHydratorTest {

    private ClaimantProvidedCaseFieldsHydrator underTest;
    private PcsCaseEntity caseEntity;
    private ClaimEntity claim;

    @BeforeEach
    void setUp() {
        UploadTimestampProvider uploadTimestampProvider = mock(UploadTimestampProvider.class);
        underTest = new ClaimantProvidedCaseFieldsHydrator(
            new TenancyLicenceView(uploadTimestampProvider),
            new NoticeOfPossessionView(),
            new RentDetailsView(),
            new RentArrearsView(uploadTimestampProvider));
        caseEntity = PcsCaseEntity.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();
        claim = ClaimEntity.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).build();
        caseEntity.setClaims(new ArrayList<>(List.of(claim)));
    }

    @Test
    void shouldGiveAFilteredPayloadTheRentAnswersSoTheRentArrearsTabIsBuilt() {
        caseEntity.setTenancyLicence(TenancyLicenceEntity.builder()
            .type(CombinedLicenceType.ASSURED_TENANCY)
            .rentAmount(new BigDecimal("1200"))
            .rentFrequency(RentPaymentFrequency.MONTHLY)
            .build());
        claim.setRentArrears(RentArrearsEntity.builder().totalRentArrears(new BigDecimal("3000")).build());
        PCSCase filteredPayload = PCSCase.builder().build();

        underTest.hydrate(filteredPayload, caseEntity);
        RentArrearsTabDetails tab = new RentArrearsTabDetailsBuilder()
            .buildDetailedRentArrearsTabDetails(filteredPayload, caseEntity, false);

        assertThat(filteredPayload.getShowRentSectionPage()).isEqualTo(YesOrNo.YES);
        assertThat(tab).isNotNull();
        assertThat(tab.getRentAmount()).isEqualTo("£1200");
        assertThat(tab.getArrearsTotal()).isEqualTo("£3000");
    }

    @Test
    void shouldGiveAPayloadWithoutACountryTheWalesNoticeAndTenancyFields() {
        caseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        caseEntity.setTenancyLicence(
            TenancyLicenceEntity.builder().type(CombinedLicenceType.STANDARD_CONTRACT).build());
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.YES).noticeType("RHW20").build());
        PCSCase filteredPayload = PCSCase.builder().build();

        underTest.hydrate(filteredPayload, caseEntity);

        assertThat(filteredPayload.getLegislativeCountry()).isEqualTo(LegislativeCountry.WALES);
        assertThat(filteredPayload.getWalesNoticeDetails().getTypeOfNoticeServed()).isEqualTo("RHW20");
        assertThat(filteredPayload.getNoticeServed()).isNull();
        assertThat(filteredPayload.getOccupationLicenceDetailsWales()).isNotNull();
        assertThat(filteredPayload.getTenancyLicenceDetails()).isNull();
        assertThat(filteredPayload.isPrivateLandlordCase()).isTrue();
    }
}

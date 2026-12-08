package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeServiceMethodTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.view.UploadTimestampProvider;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class NoticeDetailsBuilderPrivateLandlordTest {

    private static final String NO_ANSWER = " ";

    private final CitizenClaimTabDetailsBuilder citizenClaimTabDetailsBuilder =
        mock(CitizenClaimTabDetailsBuilder.class);
    private final NoticeDetailsBuilder underTest =
        new NoticeDetailsBuilder(mock(UploadTimestampProvider.class), citizenClaimTabDetailsBuilder);

    @Test
    void shouldShowEveryMethodAndTheEarliestDateAsTheDateOfService() {
        PCSCase pcsCase = privateLandlordCase(LegislativeCountry.ENGLAND);
        pcsCase.setNoticeServed(YesOrNo.YES);
        pcsCase.setNoticeServedDetails(NoticeServedDetails.builder()
            .serviceMethods(EnumSet.of(NoticeServiceMethod.EMAIL, NoticeServiceMethod.FIRST_CLASS_POST))
            .emailAddress("tenant@example.com")
            .emailSentDate(LocalDate.of(2026, 3, 3))
            .postedDate(LocalDate.of(2026, 3, 1))
            .privateLandlordAbleToUploadDocument(VerticalYesNo.NO)
            .unableToUploadReason("Lost it")
            .build());

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, new PcsCaseEntity());

        assertThat(tab.getNoticeServed()).isEqualTo("Yes");
        assertThat(tab.getNoticeDate()).isEqualTo("1 March 2026");
        assertThat(tab.getNoticeMethod()).isNull();
        assertThat(tab.getNoticeServiceMethods())
            .extracting(ListValue::getValue)
            .extracting(NoticeServiceMethodTabDetails::getMethod, NoticeServiceMethodTabDetails::getDateServed,
                        NoticeServiceMethodTabDetails::getDetails)
            .containsExactly(
                tuple(NoticeServiceMethod.FIRST_CLASS_POST.getLabel(), "1 March 2026", null),
                tuple(NoticeServiceMethod.EMAIL.getLabel(), "3 March 2026", "tenant@example.com"));
        assertThat(tab.getNoticeUploaded()).isEqualTo("No");
        assertThat(tab.getReasonsForNoNoticeDocument()).isEqualTo("Lost it");
    }

    @Test
    void shouldShowTheReasonWhenNoticeWasNotServed() {
        PCSCase pcsCase = privateLandlordCase(LegislativeCountry.ENGLAND);
        pcsCase.setNoticeServed(YesOrNo.NO);
        pcsCase.setNoticeNotServedReason("The tenant left");

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, new PcsCaseEntity());

        assertThat(tab.getNoticeServed()).isEqualTo("No");
        assertThat(tab.getStatement()).isEqualTo("The tenant left");
        assertThat(tab.getNoticeServiceMethods()).isNull();
    }

    @Test
    void shouldShowTheNoticeTypeAndReasonInWales() {
        PCSCase served = privateLandlordCase(LegislativeCountry.WALES);
        served.setWalesNoticeDetails(WalesNoticeDetails.builder()
                                         .noticeServed(YesOrNo.YES).typeOfNoticeServed("RHW20").build());
        PCSCase notServed = privateLandlordCase(LegislativeCountry.WALES);
        notServed.setWalesNoticeDetails(WalesNoticeDetails.builder()
                                            .noticeServed(YesOrNo.NO).noticeStatement("Not needed").build());

        NoticeTabDetails servedTab = underTest.buildNoticeTabDetails(served, new PcsCaseEntity());
        NoticeTabDetails notServedTab = underTest.buildNoticeTabDetails(notServed, new PcsCaseEntity());

        assertThat(servedTab.getTypeOfNoticeServed()).isEqualTo("RHW20");
        assertThat(servedTab.getNoticeDate()).isEqualTo(NO_ANSWER);
        assertThat(notServedTab.getStatement()).isEqualTo("Not needed");
    }

    @Test
    void shouldNotAddTheCitizenNoticeDetailsToALegalRepPrivateLandlordClaim() {
        PCSCase pcsCase = privateLandlordCase(LegislativeCountry.ENGLAND);
        pcsCase.setNoticeServed(YesOrNo.NO);
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();

        underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        verify(citizenClaimTabDetailsBuilder, never()).addNoticeDetails(any(), any());
    }

    @Test
    void shouldKeepTheCitizenNoticeTabForACitizenPrivateLandlordClaim() {
        PCSCase pcsCase = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantType(privateLandlordClaimantType())
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(NoticeServedDetails.builder()
                                     .serviceMethod(NoticeServiceMethod.FIRST_CLASS_POST)
                                     .postedDate(LocalDate.of(2026, 3, 1))
                                     .build())
            .build();
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST.getLabel());
        assertThat(tab.getNoticeServiceMethods()).isNull();
        verify(citizenClaimTabDetailsBuilder).addNoticeDetails(tab, pcsCaseEntity);
    }

    private static PCSCase privateLandlordCase(LegislativeCountry country) {
        return PCSCase.builder()
            .legislativeCountry(country)
            .claimantType(privateLandlordClaimantType())
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .build();
    }

    private static DynamicStringList privateLandlordClaimantType() {
        return DynamicStringList.builder()
            .value(DynamicStringListElement.builder()
                       .code(ClaimantType.PRIVATE_LANDLORD.name())
                       .label(ClaimantType.PRIVATE_LANDLORD.getLabel())
                       .build())
            .build();
    }
}

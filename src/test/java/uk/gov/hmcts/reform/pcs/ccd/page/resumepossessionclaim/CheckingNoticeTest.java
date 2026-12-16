package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;
import uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CheckingNoticeTest extends BasePageTest {

    @Mock
    private RentSectionRoutingService rentSectionRoutingService;

    private final TextAreaValidationService textAreaValidationService = new TextAreaValidationService();

    @BeforeEach
    void setUp() {
        setPageUnderTest(new CheckingNotice(rentSectionRoutingService, textAreaValidationService));
    }

    @Test
    void shouldSetShowRentSectionPageToYesWhenRoutingServiceReturnsYes() {
        // Given
        PCSCase caseData = PCSCase.builder().build();
        when(rentSectionRoutingService.shouldShowRentSection(any(PCSCase.class)))
            .thenReturn(YesOrNo.YES);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getData()).isSameAs(caseData);
        assertThat(response.getData().getShowRentSectionPage()).isEqualTo(YesOrNo.YES);
        verify(rentSectionRoutingService).shouldShowRentSection(caseData);
    }

    @Test
    void shouldSetShowRentSectionPageToNoWhenRoutingServiceReturnsNo() {
        // Given
        PCSCase caseData = PCSCase.builder().build();
        when(rentSectionRoutingService.shouldShowRentSection(any(PCSCase.class)))
            .thenReturn(YesOrNo.NO);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getData()).isSameAs(caseData);
        assertThat(response.getData().getShowRentSectionPage()).isEqualTo(YesOrNo.NO);
        verify(rentSectionRoutingService).shouldShowRentSection(caseData);
    }


    @Test
    void shouldRevealTheReasonForNotServingNoticeOnlyToAPrivateLandlord() {
        Field reason = field("noticeNotServedReason");

        assertThat(reason.getShowCondition())
            .isEqualTo("noticeServed=\"No\" AND claimantTypePrivateLandlord=\"Yes\"");
        assertThat(reason.getLabel()).isEqualTo("Why haven’t you served notice?");
    }

    @Test
    void shouldAskTheNoticeServedQuestionWithoutAShowCondition() {
        assertThat(field("noticeServed").getShowCondition()).isNull();
    }

    @Test
    void shouldClearTheReasonWhenAPrivateLandlordServedNotice() {
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .noticeServed(YesOrNo.YES)
            .privateLandlordClaim(PrivateLandlordClaim.builder().noticeNotServedReason("Lost it").build())
            .build();

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(errors(response)).isEmpty();
        assertThat(response.getData().privateLandlordClaim().getNoticeNotServedReason()).isNull();
    }

    @Test
    void shouldClearTheNoticeDetailsWhenAPrivateLandlordDidNotServeNotice() {
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .noticeServed(YesOrNo.NO)
            .privateLandlordClaim(PrivateLandlordClaim.builder().noticeNotServedReason("The tenant left").build())
            .noticeServedDetails(NoticeServedDetails.builder()
                                     .serviceMethods(Set.of(NoticeServiceMethod.EMAIL))
                                     .emailAddress("tenant@example.com")
                                     .emailSentDate(LocalDate.of(2025, 3, 1))
                                     .documents(DocumentTestData.documentsWithFilenames("notice.pdf"))
                                     .build())
            .build();

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(errors(response)).isEmpty();
        assertThat(response.getData().privateLandlordClaim().getNoticeNotServedReason()).isEqualTo("The tenant left");
        assertThat(response.getData().getNoticeServedDetails()).isEqualTo(new NoticeServedDetails());
    }

    @Test
    void shouldRejectAReasonLongerThan500Characters() {
        PCSCase caseData = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .noticeServed(YesOrNo.NO)
            .privateLandlordClaim(PrivateLandlordClaim.builder().noticeNotServedReason("a".repeat(501)).build())
            .build();

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(errors(response)).containsExactly(
            "In ‘Why haven’t you served notice?’, you have entered more than the maximum number of characters (500)");
    }

    @Test
    void shouldLeaveASocialLandlordsNoticeAnswersAlone() {
        NoticeServedDetails noticeServedDetails = NoticeServedDetails.builder()
            .serviceMethod(NoticeServiceMethod.FIRST_CLASS_POST)
            .postedDate(LocalDate.of(2025, 3, 1))
            .build();
        PCSCase caseData = PCSCase.builder()
            .noticeServed(YesOrNo.NO)
            .noticeServedDetails(noticeServedDetails)
            .build();

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        assertThat(errors(response)).isEmpty();
        assertThat(response.getData().getNoticeServedDetails()).isSameAs(noticeServedDetails);
        assertThat(noticeServedDetails.getPostedDate()).isEqualTo(LocalDate.of(2025, 3, 1));
    }

    private static List<String> errors(AboutToStartOrSubmitResponse<PCSCase, State> response) {
        String errors = response.getErrorMessageOverride();
        return errors == null ? List.of() : List.of(errors.split("\n"));
    }

    private Field field(String id) {
        return event.getFields().getFields().stream()
            .map(Field.FieldBuilder::build)
            .filter(field -> id.equals(field.getId()))
            .findFirst()
            .orElseThrow();
    }
}

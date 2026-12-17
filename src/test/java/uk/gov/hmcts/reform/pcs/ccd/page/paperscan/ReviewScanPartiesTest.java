package uk.gov.hmcts.reform.pcs.ccd.page.paperscan;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.DefendantValidator;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class ReviewScanPartiesTest {

    private final DefendantValidator defendantValidator = mock(DefendantValidator.class);
    private final ReviewScanParties underTest = new ReviewScanParties(defendantValidator);

    @Test
    void shouldAskForTheOtherDefendantWhenAnotherIsSaidToBeAddedButNoneIs() {
        assertThat(midEvent(VerticalYesNo.YES, null).getErrors())
            .containsExactly("Add the other defendant or answer No");
        assertThat(midEvent(VerticalYesNo.YES, List.of()).getErrors())
            .containsExactly("Add the other defendant or answer No");
    }

    @Test
    void shouldAcceptAnotherDefendantThatWasAdded() {
        // Given
        List<ListValue<DefendantDetails>> added = List.of(
            ListValue.<DefendantDetails>builder().id("1").value(DefendantDetails.builder().build()).build());

        // When / Then
        assertThat(midEvent(VerticalYesNo.YES, added).getErrors()).isNullOrEmpty();
    }

    @Test
    void shouldAcceptNoOtherDefendant() {
        assertThat(midEvent(VerticalYesNo.NO, null).getErrors()).isNullOrEmpty();
    }

    @Test
    void shouldRunTheOnlineDefendantValidationAndShowItsErrors() {
        // Given
        DefendantDetails defendant = DefendantDetails.builder().build();
        PCSCase caseData = PCSCase.builder().defendant1(defendant).addAnotherDefendant(VerticalYesNo.NO).build();
        when(defendantValidator.validateDefendant1(defendant, false))
            .thenReturn(List.of("Enter a valid postcode", "Enter a town"));
        CaseDetails<PCSCase, State> details = new CaseDetails<>();
        details.setData(caseData);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = underTest.midEvent(details, null);

        // Then
        assertThat(response.getErrorMessageOverride()).isEqualTo("Enter a valid postcode\nEnter a town");
    }

    @Test
    void shouldValidateTheAdditionalDefendantsWhenThereAreSome() {
        // Given
        DefendantDetails defendant = DefendantDetails.builder().build();
        List<ListValue<DefendantDetails>> added = List.of(
            ListValue.<DefendantDetails>builder().id("1").value(DefendantDetails.builder().build()).build());
        PCSCase caseData = PCSCase.builder().defendant1(defendant).addAnotherDefendant(VerticalYesNo.YES)
            .additionalDefendants(added).build();
        when(defendantValidator.validateAdditionalDefendants(added)).thenReturn(List.of("bad second defendant"));
        CaseDetails<PCSCase, State> details = new CaseDetails<>();
        details.setData(caseData);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = underTest.midEvent(details, null);

        // Then
        assertThat(response.getErrorMessageOverride()).isEqualTo("bad second defendant");
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(
        VerticalYesNo addAnother, List<ListValue<DefendantDetails>> additional) {
        PCSCase caseData = PCSCase.builder().addAnotherDefendant(addAnother).additionalDefendants(additional).build();
        CaseDetails<PCSCase, State> details = new CaseDetails<>();
        details.setData(caseData);
        return underTest.midEvent(details, null);
    }
}

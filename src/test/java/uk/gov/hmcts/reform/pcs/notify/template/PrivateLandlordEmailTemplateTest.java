package uk.gov.hmcts.reform.pcs.notify.template;

import io.pebbletemplates.pebble.PebbleEngine;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uk.gov.hmcts.reform.pcs.config.PebbleConfiguration;

import java.io.IOException;
import java.io.StringWriter;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class PrivateLandlordEmailTemplateTest {

    private static final String FOOTER = """
        ---

        ## Telephone

        0300 123 7050
        Hours: 8.30am to 5pm, Monday to Friday
        Find out about call charges: https://www.gov.uk/call-charges

        ## Email

        Use the [find a court or tribunal service](https://www.gov.uk/find-court-tribunal) to get your local \
        court's email address.

        If you do not know the name of your local court, select the 'Money' category and then the 'Housing' \
        category to find it.""";

    private final PebbleEngine emailPebbleEngine = new PebbleConfiguration().emailPebbleEngine();

    @ParameterizedTest
    @EnumSource(PrivateLandlordEmailTemplate.class)
    void shouldHaveAnEnglishTemplateForEveryEmail(PrivateLandlordEmailTemplate template) {
        assertThat(getClass().getResource("/templates/notify/en/" + template.getBodyTemplatePath() + ".peb"))
            .isNotNull();
    }

    @Test
    void shouldRenderTheClaimSavedForLaterEmail() throws IOException {
        String email = render(PrivateLandlordEmailTemplate.CLAIM_SAVED_FOR_LATER, Map.of(
            "toLineClaimantName", "Sam Landlord",
            "caseNumber", "1234-5678-9012-3456",
            "caseName", "Sam Landlord v Persons Unknown"
        ));

        assertThat(email).isEqualTo("""
            Dear Sam Landlord

            Case number: 1234-5678-9012-3456
            Case name: Sam Landlord v Persons Unknown

            Your possession claim has been saved as a draft.

            Your draft will be deleted if you do not submit and pay within 30 days of starting it. You will then \
            need to start a new claim.

            To continue your claim, log in to your online account.

            To sign in to your account, go to: https://possession-claims.service.gov.uk to log in.

            HM Courts and Tribunals Service

            """ + FOOTER);
        assertThat(PrivateLandlordEmailTemplate.CLAIM_SAVED_FOR_LATER.getEnglishSubject())
            .isEqualTo("Claim saved as a draft");
    }

    @Test
    void shouldRenderTheClaimIssuedEmailWithALinkToTheClaimantDashboard() throws IOException {
        String email = render(PrivateLandlordEmailTemplate.CLAIM_ISSUED, Map.of(
            "firstName", "Sam",
            "lastName", "Landlord",
            "caseNumber", "1234-5678-9012-3456",
            "caseName", "Sam Landlord v Alex Tenant",
            "nextStepUrl", "https://pcs.example/case/1234567890123456/claimant-dashboard"
        ));

        assertThat(email).isEqualTo("""
            Dear Sam Landlord

            Case number: 1234-5678-9012-3456
            Case name: Sam Landlord v Alex Tenant

            Your possession claim has been made.

            If you need to submit a general application as part of this claim, you should submit it by the end of \
            the next working day.

            You can make a general application from your claim's dashboard. Under 'I want to...', select 'Ask the \
            court to make an order (make a general application)'.

            If you need support before or during a hearing, you should request this as soon as possible.

            ## What happens next

            The claim will be sent to the defendants and they will be given the opportunity to submit a response. \
            A hearing date will be scheduled where a judge will listen to both sides and make a decision.

            To sign in to your account, go to: \
            [https://possession-claims.service.gov.uk/](https://pcs.example/case/1234567890123456/claimant-dashboard) \
            to log in.

            HM Courts and Tribunals Service

            """ + FOOTER);
        assertThat(PrivateLandlordEmailTemplate.CLAIM_ISSUED.getEnglishSubject())
            .isEqualTo("Possession claim made");
    }

    @Test
    void shouldEscapeMarkdownInTheNamesTheUserGave() throws IOException {
        String email = render(PrivateLandlordEmailTemplate.CLAIM_SAVED_FOR_LATER, Map.of(
            "toLineClaimantName", "[Sam](https://evil.example)",
            "caseNumber", "1234-5678-9012-3456",
            "caseName", "# Sam *Landlord*"
        ));

        assertThat(email)
            .contains("Dear \\[Sam]\\(https://evil.example)")
            .contains("Case name: \\# Sam \\*Landlord\\*");
    }

    private String render(PrivateLandlordEmailTemplate template, Map<String, Object> context) throws IOException {
        StringWriter writer = new StringWriter();
        emailPebbleEngine.getTemplate("notify/en/" + template.getBodyTemplatePath()).evaluate(writer, context);
        return writer.toString().trim();
    }
}

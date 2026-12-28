package uk.gov.hmcts.reform.pcs.ccd.tasklist;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskStatus;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.event.ClaimTaskListSections;
import uk.gov.hmcts.reform.pcs.ccd.service.PrivateLandlordTenancyAnswersCleaner;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.AssuredTenancyRentSectionRoutingPolicy;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * A legal representative's claim continued page by page through the claim's real pages, as Manage Case sends it:
 * the event starts with the saved answers, and each page is sent with the data the page before returned.
 */
class ClaimContinuedToTheEndTest {

    private static final String TENANCY = "tenancy-and-grounds";
    private static final String NOTICE = "notice";
    private static final String RENT_ARREARS = "rent-arrears";
    private static final String CIRCUMSTANCES = "circumstances";
    private static final String NOT_READY = "resumePossessionClaimSummaryNotReady";
    private static final String FIRST_TENANCY_PAGE = "tenancyLicenceDetails";
    private static final String LAST_PAGE_BEFORE_THE_SUMMARY = "wantToUploadDocuments";

    private static final String ANSWERS = """
        {"legislativeCountry":"England","claimantTypePrivateLandlord":"Yes",
        "propertyAddress":{"AddressLine1":"1 Rse Way","PostTown":"London","PostCode":"W3 7RX"},
        "claimMadeFor":"MY_ORGANISATION","claimAgainstTrespassers":"NO",
        "claimantType":{"value":{"code":"PRIVATE_LANDLORD","label":"Private landlord"},
        "list_items":[{"code":"PRIVATE_LANDLORD","label":"Private landlord"}]},
        "orgNameFound":"Yes","claimantName":"Test Organisation","isClaimantNameCorrect":"YES",
        "claimantContactEmail":"pcs-solicitor1@example.com","isCorrectClaimantContactEmail":"YES",
        "orgAddressFound":"Yes","organisationAddress":{"AddressLine1":"10 Org Street","PostTown":"Cardiff",
        "PostCode":"CF24 5JT"},"formattedClaimantContactAddress":"10 Org Street<br>Cardiff<br>CF24 5JT",
        "isCorrectClaimantContactAddress":"YES","claimantProvidePhoneNumber":"NO",
        "defendant1":{"nameKnown":"YES","firstName":"Rhys","lastName":"Example","addressKnown":"NO"},
        "addAnotherDefendant":"NO",
        "tenancy_PrivateLandlordTypeOfTenancyLicence":"ASSURED_TENANCY","tenancy_TenancyLicenceDate":"2021-04-03",
        "tenancy_HasCopyOfTenancyLicence":"NO","tenancy_ReasonsForNoTenancyLicenceDocuments":"Destroyed.",
        "mediationAttempted":"NO","settlementAttempted":"NO",
        "noticeServed":"Yes","notice_ServiceMethods":["FIRST_CLASS_POST"],"notice_PostedDate":"2026-10-01",
        "notice_PrivateLandlordAbleToUploadDocument":"NO","notice_UnableToUploadReason":"Lost.",
        "rentDetails_CurrentRent":"95000","rentDetails_Frequency":"MONTHLY",
        "rentArrears_Total":"285000","rentArrears_RecoveryAttempted":"NO",
        "rentArrears_StatementDocuments":[{"id":"1","value":{"document_url":"http://dm/documents/1",
        "document_binary_url":"http://dm/documents/1/binary","document_filename":"statement.pdf"}}],
        "arrearsJudgmentWanted":"NO",
        "claimantCircumstancesSelect":"NO","hasDefendantCircumstancesInfo":"NO",
        "additionalReasonsForPossession":{"hasReasons":"NO"},
        "wantToUploadDocuments":"NO"}""";

    private static final String RENT_ARREARS_GROUNDS = """
        {"claimDueToRentArrears":"Yes",
        "rentArrears_RentArrearsGrounds":["SERIOUS_RENT_ARREARS_GROUND8","PERSISTENT_DELAY_GROUND11"],
        "hasOtherAdditionalGrounds":"No"}""";

    private static final String RENT_ARREARS_GROUND_ON_THE_NO_ARREARS_LIST = """
        {"claimDueToRentArrears":"No",
        "plGrounds_NoArrearsMandatoryGrounds":["GROUND_1","GROUND_8"],
        "plAssuredReasons_Ground1":"Moving back in."}""";

    /** About you was left after its first page and the tenancy section after its tenancy page. */
    private static final List<String> SAVED_BEFORE = List.of(
        "claimMadeForPage", "claimantInformation", "selectClaimantType", "selectClaimType", "defendantsDetails",
        FIRST_TENANCY_PAGE);

    private final ClaimEventHarness harness = new ClaimEventHarness();

    @Test
    void shouldFinishTheSectionsContinuedThroughToCompleteTheOtherSectionsFirst() {
        JsonNode answers = answers(RENT_ARREARS_GROUNDS);
        startWith(answers);

        JsonNode last = continueThrough(answers);

        assertThat(last.path(NOT_READY).asText()).contains("Return to the task list");
        assertThat(harness.statuses(storedCase())).containsAllEntriesOf(Map.of(
            ClaimTaskListSections.ABOUT_YOU, TaskStatus.IN_PROGRESS,
            TENANCY, TaskStatus.DONE,
            NOTICE, TaskStatus.DONE,
            RENT_ARREARS, TaskStatus.DONE,
            CIRCUMSTANCES, TaskStatus.DONE,
            ClaimTaskListSections.UPLOAD_DOCUMENTS, TaskStatus.DONE));
    }

    @Test
    void shouldMakeTheClaimOneForRentArrearsOnceTheUserMovesOnFromARentArrearsGroundOnTheNoArrearsList() {
        JsonNode answers = answers(RENT_ARREARS_GROUND_ON_THE_NO_ARREARS_LIST);
        startWith(answers);

        continueThrough(answers);

        JsonNode draft = harness.draft();
        assertThat(draft.path("claimDueToRentArrears").asText()).isEqualTo("Yes");
        assertThat(draft.path("rentArrears_RentArrearsGrounds")).extracting(JsonNode::asText)
            .containsExactly("SERIOUS_RENT_ARREARS_GROUND8");
        assertThat(draft.path("plGrounds_AdditionalMandatoryGrounds")).extracting(JsonNode::asText)
            .containsExactly("GROUND_1");
        assertThat(draft.has("plGrounds_NoArrearsMandatoryGrounds")).isFalse();
        assertThat(draft.path("plAssuredReasons_Ground1").asText()).isEqualTo("Moving back in.");
        assertThat(harness.statuses(storedCase())).containsAllEntriesOf(Map.of(
            TENANCY, TaskStatus.DONE,
            RENT_ARREARS, TaskStatus.DONE));
        assertThat(harness.session().summary(storedCase()).orElseThrow())
            .contains("Serious rent arrears (ground 8)");

        PCSCase submitted = (PCSCase) harness.session().mergeForSubmit(storedCase());
        new PrivateLandlordTenancyAnswersCleaner().clearStaleAnswers(
            submitted, new RentSectionRoutingService(List.of(new AssuredTenancyRentSectionRoutingPolicy())));
        assertThat(submitted.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(submitted.getAssuredRentArrearsPossessionGrounds().getRentArrearsGrounds())
            .extracting(Enum::name).containsExactly("SERIOUS_RENT_ARREARS_GROUND8");
    }

    private JsonNode answers(String grounds) {
        ObjectNode answers = (ObjectNode) read(ANSWERS);
        answers.setAll((ObjectNode) read(grounds));
        return answers;
    }

    private void startWith(JsonNode answers) {
        ObjectNode draft = answers.deepCopy();
        ArrayNode saved = draft.putArray("savedPageIds");
        SAVED_BEFORE.forEach(saved::add);
        harness.storedDraft.set(draft.toString());
    }

    /**
     * Continues from each page Manage Case would show, from the tenancy section's first page to the last page before
     * the summary, and returns the last response's data. Each page must be accepted, and must still be shown by its
     * own response, or Manage Case could not leave it.
     */
    private JsonNode continueThrough(JsonNode started) {
        JsonNode form = started;
        List<String> pages = harness.pageIds();
        for (String page : pages.subList(pages.indexOf(FIRST_TENANCY_PAGE),
                                         pages.indexOf(LAST_PAGE_BEFORE_THE_SUMMARY) + 1)) {
            if (harness.hiddenPages(form).contains(page)) {
                continue;
            }
            AboutToStartOrSubmitResponse<PCSCase, State> response = harness.continueFrom(page, harness.toCase(form));
            assertThat(response.getErrors()).as("errors on %s", page).isNullOrEmpty();
            assertThat(response.getErrorMessageOverride()).as("error on %s", page).isNull();
            form = harness.dataOf(response);
            assertThat(harness.hiddenPages(form)).as("pages hidden by %s's response", page).doesNotContain(page);
        }
        return form;
    }

    private static PCSCase storedCase() {
        return PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .propertyAddress(AddressUK.builder().addressLine1("1 Rse Way").postTown("London").postCode("W3 7RX")
                                 .build())
            .build();
    }

    private JsonNode read(String json) {
        try {
            return harness.mapper.readTree(json);
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}

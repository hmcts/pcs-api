package uk.gov.hmcts.reform.pcs.ccd.page.resumepossessionclaim;

import java.time.ZoneId;
import java.time.Clock;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CanUploadNoticeServedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.NoticeDetailsService;
import uk.gov.hmcts.reform.pcs.ccd.service.TextAreaValidationService;
import uk.gov.hmcts.reform.pcs.ccd.testutil.DocumentTestData;

import java.time.LocalDate;
import java.util.List;
import java.util.EnumSet;
import java.util.Set;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.argumentSet;
import static uk.gov.hmcts.reform.pcs.ccd.service.FileUploadValidationService.NOTICE_DOCUMENT_REQUIRED;

class NoticeDetailsPrivateLandlordTest extends BasePageTest {

    private static final LocalDate YESTERDAY = LocalDate.now().minusDays(1);
    private static final String NOT_PRIVATE_LANDLORD = "claimantTypePrivateLandlord!=\"Yes\"";
    private static final String PRIVATE_LANDLORD = "claimantTypePrivateLandlord=\"Yes\"";
    private static final Pattern OPEN_BRACKET_NOT_EQUALS = Pattern.compile("\\(\\s*+\\w++!=");
    private static final Pattern NOT_EQUALS_CLOSE_BRACKET = Pattern.compile("!=\"[^\"]*+\"\\)");

    @BeforeEach
    void setUp() {
        TextAreaValidationService textAreaValidationService = new TextAreaValidationService();
        setPageUnderTest(new NoticeDetails(
            new NoticeDetailsService(textAreaValidationService, Clock.system(ZoneId.of("Europe/London"))),
                    textAreaValidationService,
            DocumentTestData.restrictionEnabledFileUploadValidationService()));
    }

    @Test
    void shouldAskASocialLandlordForOneMethodAndAPrivateLandlordForSeveral() {
        assertThat(field("notice_ServiceMethod").getShowCondition()).isEqualTo(NOT_PRIVATE_LANDLORD);
        assertThat(field("notice_ServiceMethods").getShowCondition()).isEqualTo(PRIVATE_LANDLORD);
    }

    @Test
    void shouldAskASocialLandlordAndAPrivateLandlordTheirOwnUploadQuestion() {
        assertThat(field("notice_AbleToUploadDocument").getShowCondition()).isEqualTo(NOT_PRIVATE_LANDLORD);
        assertThat(field("notice_PrivateLandlordAbleToUploadDocument").getShowCondition())
            .isEqualTo(PRIVATE_LANDLORD);
        assertThat(field("notice_Documents").getShowCondition())
            .isEqualTo("notice_AbleToUploadDocument=\"Yes\" OR notice_PrivateLandlordAbleToUploadDocument=\"YES\"");
        assertThat(field("notice_UnableToUploadReason").getShowCondition())
            .isEqualTo("notice_AbleToUploadDocument=\"No\" OR notice_PrivateLandlordAbleToUploadDocument=\"NO\"");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "notice_HandedOverDate", "notice_EmailSentDate", "notice_OtherElectronicDate", "notice_OtherDate",
        "notice_Documents"
    })
    void shouldRequireWhatIsAlwaysNeededOnceItIsShown(String fieldId) {
        assertThat(field(fieldId).getContext()).isEqualTo(DisplayContext.Mandatory);
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "notice_PostedDate", "notice_DeliveredDate", "notice_PersonName", "notice_EmailAddress",
        "notice_OtherElectronicExplanation", "notice_OtherExplanation",
        "notice_HandedOverDateTime", "notice_EmailSentDateTime", "notice_OtherElectronicDateTime",
        "notice_OtherDateTime"
    })
    void shouldLeaveOptionalWhatASocialLandlordMayLeaveBlank(String fieldId) {
        assertThat(field(fieldId).getContext()).isEqualTo(DisplayContext.Optional);
    }

    @Test
    void shouldNotPutANotEqualsConditionNextToABracket() {
        // The definition store refuses "(field!=..." and "...!=\"x\")"
        assertThat(event.getFields().getFields().stream().map(builder -> builder.build().getShowCondition()))
            .filteredOn(condition -> condition != null)
            .noneMatch(condition -> OPEN_BRACKET_NOT_EQUALS.matcher(condition).find()
                || NOT_EQUALS_CLOSE_BRACKET.matcher(condition).find());
    }

    @ParameterizedTest
    @MethodSource("methodFields")
    void shouldRevealEachTickedMethodsFields(String fieldId, String expectedShowCondition) {
        assertThat(field(fieldId).getShowCondition()).isEqualTo(expectedShowCondition);
    }

    private static String single(String method) {
        return NOT_PRIVATE_LANDLORD + " AND notice_ServiceMethod=\"" + method + "\"";
    }

    private static String multi(String method) {
        return PRIVATE_LANDLORD + " AND notice_ServiceMethodsCONTAINS\"" + method + "\"";
    }

    private static String chosen(String method) {
        return "notice_ServiceMethod=\"" + method + "\" OR notice_ServiceMethodsCONTAINS\"" + method + "\"";
    }

    private static Stream<Arguments> methodFields() {
        return Stream.of(
            argumentSet("Posted date", "notice_PostedDate",
                        chosen("FIRST_CLASS_POST")),
            argumentSet("Delivered date", "notice_DeliveredDate",
                        chosen("DELIVERED_PERMITTED_PLACE")),
            argumentSet("Person name", "notice_PersonName",
                        chosen("PERSONALLY_HANDED")),
            argumentSet("Handed over date and time", "notice_HandedOverDateTime",
                        single("PERSONALLY_HANDED")),
            argumentSet("Handed over date", "notice_HandedOverDate",
                        multi("PERSONALLY_HANDED")),
            argumentSet("Email address", "notice_EmailAddress",
                        chosen("EMAIL")),
            argumentSet("Emailed date and time", "notice_EmailSentDateTime", single("EMAIL")),
            argumentSet("Emailed date", "notice_EmailSentDate", multi("EMAIL")),
            argumentSet("Other electronic date and time", "notice_OtherElectronicDateTime",
                        single("OTHER_ELECTRONIC")),
            argumentSet("Other electronic date", "notice_OtherElectronicDate",
                        multi("OTHER_ELECTRONIC")),
            argumentSet("Other date and time", "notice_OtherDateTime", single("OTHER")),
            argumentSet("Other date", "notice_OtherDate", multi("OTHER"))
        );
    }

    @Test
    void shouldAcceptSeveralMethodsEachWithItsOwnDate() {
        NoticeServedDetails details = served(EnumSet.of(NoticeServiceMethod.EMAIL,
                                                        NoticeServiceMethod.FIRST_CLASS_POST));
        details.setEmailAddress("tenant@example.com");
        details.setEmailSentDate(YESTERDAY);
        details.setPostedDate(YESTERDAY.minusDays(2));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(privateLandlord(details));

        assertThat(errors(response)).isEmpty();
        assertThat(details.getEmailSentDate()).isEqualTo(YESTERDAY);
        assertThat(details.getPostedDate()).isEqualTo(YESTERDAY.minusDays(2));
    }

    @Test
    void shouldRequireAtLeastOneMethod() {
        AboutToStartOrSubmitResponse<PCSCase, State> response =
            callMidEventHandler(privateLandlord(served(Set.of())));

        assertThat(errors(response)).containsExactly("Select how you served the notice");
    }

    @ParameterizedTest
    @MethodSource("missingAnswers")
    void shouldRequireTheDateAndDetailsOfEachTickedMethod(NoticeServiceMethod method, String... expectedErrors) {
        AboutToStartOrSubmitResponse<PCSCase, State> response =
            callMidEventHandler(privateLandlord(served(Set.of(method))));

        assertThat(errors(response)).containsExactly(expectedErrors);
    }

    private static Stream<Arguments> missingAnswers() {
        return Stream.of(
            Arguments.of(NoticeServiceMethod.FIRST_CLASS_POST,
                         new String[]{"Enter the date the document was posted"}),
            Arguments.of(NoticeServiceMethod.DELIVERED_PERMITTED_PLACE,
                         new String[]{"Enter the date the document was delivered"}),
            Arguments.of(NoticeServiceMethod.PERSONALLY_HANDED,
                         new String[]{"Enter the name of the person the document was left with",
                             "Enter the date the document was handed over"}),
            Arguments.of(NoticeServiceMethod.EMAIL,
                         new String[]{"Enter the email address the document was sent to",
                             "Enter the date the document was emailed"}),
            Arguments.of(NoticeServiceMethod.OTHER_ELECTRONIC,
                         new String[]{"Enter how the notice was served", "Enter the date the message was sent"}),
            Arguments.of(NoticeServiceMethod.OTHER,
                         new String[]{"Enter how the notice was served", "Enter the date the document was served"})
        );
    }

    @Test
    void shouldNotCheckTheFieldsOfUntickedMethods() {
        NoticeServedDetails details = served(Set.of(NoticeServiceMethod.FIRST_CLASS_POST));
        details.setPostedDate(YESTERDAY);
        details.setPersonName("x".repeat(300));
        details.setEmailSentDate(LocalDate.now().plusDays(1));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(privateLandlord(details));

        assertThat(errors(response)).isEmpty();
    }

    @Test
    void shouldRejectADateOfTodayOrLater() {
        NoticeServedDetails details = served(EnumSet.of(NoticeServiceMethod.FIRST_CLASS_POST,
                                                        NoticeServiceMethod.DELIVERED_PERMITTED_PLACE));
        details.setPostedDate(LocalDate.now());
        details.setDeliveredDate(LocalDate.now().plusDays(1));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(privateLandlord(details));

        assertThat(errors(response)).containsExactly(
            "The date the notice was posted cannot be today or in the future",
            "The date the notice was delivered cannot be today or in the future");
    }

    @Test
    void shouldAllowUpTo250CharactersOfDetailsForEachMethod() {
        NoticeServedDetails details = served(EnumSet.of(NoticeServiceMethod.PERSONALLY_HANDED,
                                                        NoticeServiceMethod.EMAIL,
                                                        NoticeServiceMethod.OTHER_ELECTRONIC,
                                                        NoticeServiceMethod.OTHER));
        details.setHandedOverDate(YESTERDAY);
        details.setEmailSentDate(YESTERDAY);
        details.setOtherElectronicDate(YESTERDAY);
        details.setOtherDate(YESTERDAY);
        details.setPersonName("a".repeat(250));
        details.setEmailAddress("b".repeat(250));
        details.setOtherElectronicExplanation("c".repeat(251));
        details.setOtherExplanation("d".repeat(251));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(privateLandlord(details));

        assertThat(errors(response)).containsExactly(
            "In ‘Give details of how the notice was served’, you have entered more than the maximum number of "
                + "characters (250)",
            "In ‘Other’, you have entered more than the maximum number of characters (250)");
    }

    @Test
    void shouldDeleteTheDetailsAndDateOfUntickedMethods() {
        NoticeServedDetails details = served(Set.of(NoticeServiceMethod.FIRST_CLASS_POST));
        details.setPostedDate(YESTERDAY);
        details.setEmailAddress("tenant@example.com");
        details.setEmailSentDate(YESTERDAY);
        details.setPersonName("J Smith");
        details.setHandedOverDate(YESTERDAY);

        callMidEventHandler(privateLandlord(details));

        assertThat(details.getPostedDate()).isEqualTo(YESTERDAY);
        assertThat(details.getEmailAddress()).isNull();
        assertThat(details.getEmailSentDate()).isNull();
        assertThat(details.getPersonName()).isNull();
        assertThat(details.getHandedOverDate()).isNull();
    }

    @Test
    void shouldRequireACopyWhenThePrivateLandlordCanUploadOne() {
        NoticeServedDetails details = served(Set.of(NoticeServiceMethod.FIRST_CLASS_POST));
        details.setPostedDate(YESTERDAY);
        details.setPrivateLandlordAbleToUploadDocument(VerticalYesNo.YES);
        details.setUnableToUploadReason("Old reason");

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(privateLandlord(details));

        assertThat(errors(response)).containsExactly(NOTICE_DOCUMENT_REQUIRED);
        assertThat(details.getUnableToUploadReason()).isNull();
    }

    @Test
    void shouldDeleteTheUploadedCopyWhenThePrivateLandlordCannotUploadOne() {
        NoticeServedDetails details = served(Set.of(NoticeServiceMethod.FIRST_CLASS_POST));
        details.setPostedDate(YESTERDAY);
        details.setPrivateLandlordAbleToUploadDocument(VerticalYesNo.NO);
        details.setUnableToUploadReason("Lost it");
        details.setDocuments(DocumentTestData.documentsWithFilenames("notice.pdf"));

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(privateLandlord(details));

        assertThat(errors(response)).isEmpty();
        assertThat(details.getDocuments()).isNull();
        assertThat(details.getUnableToUploadReason()).isEqualTo("Lost it");
    }

    @Test
    void shouldKeepASocialLandlordsUploadedCopyWhenTheyCannotUploadOne() {
        NoticeServedDetails details = NoticeServedDetails.builder()
            .serviceMethod(NoticeServiceMethod.FIRST_CLASS_POST)
            .postedDate(YESTERDAY)
            .ableToUploadDocument(CanUploadNoticeServedDocument.No)
            .unableToUploadReason("Lost it")
            .documents(DocumentTestData.documentsWithFilenames("notice.pdf"))
            .build();

        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(
            PCSCase.builder().noticeServed(YesOrNo.YES).noticeServedDetails(details).build());

        assertThat(errors(response)).isEmpty();
        assertThat(details.getDocuments()).hasSize(1);
    }

    private static NoticeServedDetails served(Set<NoticeServiceMethod> methods) {
        return NoticeServedDetails.builder()
            .serviceMethods(methods)
            .build();
    }

    private static PCSCase privateLandlord(NoticeServedDetails details) {
        return PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(details)
            .build();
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
            .orElseThrow(() -> new AssertionError("No field " + id));
    }
}

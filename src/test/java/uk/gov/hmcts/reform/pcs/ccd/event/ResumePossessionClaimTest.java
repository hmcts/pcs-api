package uk.gov.hmcts.reform.pcs.ccd.event;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.github.kagkarlsson.scheduler.SchedulerClient;
import com.github.kagkarlsson.scheduler.task.SchedulableInstance;
import com.github.kagkarlsson.scheduler.task.TaskDescriptor;
import com.github.kagkarlsson.scheduler.task.TaskInstance;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.util.LinkedMultiValueMap;
import uk.gov.hmcts.ccd.sdk.api.AfterCommit;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.tasklist.GeneratedPages;
import uk.gov.hmcts.ccd.sdk.tasklist.GeneratedSubmission;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskList;
import uk.gov.hmcts.ccd.sdk.tasklist.TaskListSection;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CompletionNextStep;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.DraftCaseDataService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.tasklist.ClaimTaskListHooks;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.ccd.view.FeatureFlagView;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mock.Strictness.LENIENT;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CompletionNextStep.SUBMIT_AND_PAY_NOW;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.resumePossessionClaim;
import static uk.gov.hmcts.reform.pcs.ccd.task.AccessCodeGenerationComponent.ACCESS_CODE_TASK_DESCRIPTOR;
import static uk.gov.hmcts.reform.pcs.feesandpay.task.FeesAndPayTaskComponent.FEES_AND_PAY_TASK_DESCRIPTOR;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.ENGLAND;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.SCOTLAND;
import static uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry.WALES;

@ExtendWith(MockitoExtension.class)
class ResumePossessionClaimTest extends BaseEventTest {

    private static final String USER_ID = UUID.randomUUID().toString();
    private static final BigDecimal CLAIM_FEE_AMOUNT = new BigDecimal("123.40");

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PartyService partyService;
    @Mock(strictness = LENIENT)
    private SecurityContextService securityContextService;
    @Mock(strictness = LENIENT)
    private UserInfo userDetails;
    @Mock
    private OrganisationService organisationService;
    @Mock
    private SchedulerClient schedulerClient;
    @Mock
    private DraftCaseDataService draftCaseDataService;
    @Mock
    private AddressFormatter addressFormatter;
    @Mock
    private FeeService feeService;
    @Mock
    private MoneyFormatter moneyFormatter;

    @Mock
    private ResumePossessionClaimConfigurer resumePossessionClaimConfigurer;
    @Mock
    private NotificationService notificationService;
    @Mock
    private FeatureFlagView featureFlagView;
    @Mock
    private ClaimTaskListHooks taskListHooks;
    @Mock
    private MidEvent<PCSCase, State> pageMidEvent;

    private ResumePossessionClaim underTest;

    @BeforeEach
    void setUp() {
        lenient().when(taskListHooks.usesTaskList()).thenReturn(true);
        doAnswer(invocation -> {
            PageBuilder pageBuilder = invocation.getArgument(0);
            pageBuilder.section(ClaimTaskListSections.aboutYou()).page("contactPreferences");
            pageBuilder.section(ClaimTaskListSections.uploadDocuments()).page("wantToUploadDocuments");
            pageBuilder.page("uploadAdditionalDocuments");
            pageBuilder.page("documentsYouveUploadedChecklist");
            pageBuilder.page("withHandler", pageMidEvent);
            pageBuilder.section(ClaimTaskListSections.checkYourAnswersAndSubmit()).page("statementOfTruth");
            return null;
        }).when(resumePossessionClaimConfigurer).configurePages(any());

        when(securityContextService.getCurrentUserDetails()).thenReturn(userDetails);
        when(userDetails.getUid()).thenReturn(USER_ID);

        underTest = new ResumePossessionClaim(
            pcsCaseService, partyService, securityContextService,
            organisationService, schedulerClient, draftCaseDataService, addressFormatter, feeService,
            moneyFormatter, resumePossessionClaimConfigurer, notificationService, featureFlagView,
            taskListHooks
        );

        setEventUnderTest(underTest, resumePossessionClaim.name());
    }

    @Test
    void shouldBeConfiguredForEventStates() {
        assertConfiguredForStates(State.AWAITING_SUBMISSION_TO_HMCTS);
    }

    @Test
    void shouldBeConfiguredAsNeverShow() {
        assertConfiguredAsNeverShow();
    }

    @Test
    void shouldShowTheApprovedWordingWhenTheSummaryCannotBeBuilt() {
        TaskList<?> taskList = (TaskList<?>) configuredEvent.getTaskList();

        assertThat(taskList.getSummaryUnavailable()).isEqualTo(
            "<p class=\"govuk-body\">Your answers cannot be shown here. "
                + "Check them in the case tabs before you continue.</p>");
    }

    @Test
    void shouldOpenTheSubmitSectionWithTheSummaryPageTheE2eTestsKnowBy() {
        TaskList<?> taskList = (TaskList<?>) configuredEvent.getTaskList();

        TaskListSection<?> submitSection = taskList.getSections().stream()
            .filter(section -> section.getId().equals(ClaimTaskListSections.CHECK_AND_SUBMIT))
            .findFirst().orElseThrow();

        assertThat(submitSection.getPageIds()).first().isEqualTo(ResumePossessionClaim.SUMMARY_PAGE_ID);
        assertThat(resumePossessionClaim.name() + ResumePossessionClaim.SUMMARY_PAGE_ID)
            .isEqualTo("resumePossessionClaimclaimSummary");
    }

    @Test
    void shouldContinueFromTheStartAgainQuestionWithTheContinueButton() {
        TaskList<?> taskList = (TaskList<?>) configuredEvent.getTaskList();

        assertThat(taskList.getStartAgain().endButtonLabel()).isEqualTo("Continue");
    }

    @Nested
    @DisplayName("Generated Start again event")
    class StartAgainTests {

        private static final String CONFIRM = "resumePossessionClaimStartAgainConfirm";

        private final List<String> resets = new ArrayList<>();
        private boolean taskListUsed = true;

        @BeforeEach
        void setUp() {
            useEvent("resumePossessionClaimStartAgain");
        }

        private SubmitResponse<State> submit(String answer) {
            Map<String, JsonNode> own = Map.of(CONFIRM, TextNode.valueOf(answer));
            GeneratedSubmission submission = new GeneratedSubmission(
                own,
                (caseReference, eventId) -> resets.add(caseReference + "/" + eventId),
                (caseReference, eventId) -> {
                    assertThat(caseReference).isEqualTo(TEST_CASE_REFERENCE);
                    assertThat(eventId).isEqualTo(resumePossessionClaim.name());
                    return taskListUsed;
                });
            return configuredEvent.submit(new EventPayload<>(TEST_CASE_REFERENCE, PCSCase.builder().build(),
                                                             new LinkedMultiValueMap<>(), new AfterCommit()),
                                          submission, null);
        }

        @Test
        void shouldBeAvailableToLegalRepresentativesOnly() {
            assertThat(configuredEvent.getGrants().asMap().keySet())
                .containsExactlyInAnyOrder(UserRole.PCS_SOLICITOR, UserRole.GA_CLAIMANT_SOLICITOR);
        }

        @Test
        void shouldBeConfiguredForTheStatesOfTheClaimEvent() {
            assertConfiguredForStates(State.AWAITING_SUBMISSION_TO_HMCTS);
        }

        @Test
        void shouldNotBeOfferedInTheNextStepDropDown() {
            assertConfiguredAsNeverShow();
        }

        @Test
        void shouldEndWithTheContinueButton() {
            assertThat(configuredEvent.getEndButtonLabel()).isEqualTo("Continue");
        }

        @Test
        void shouldEmptyTheDraftWhenTheUserConfirms() {
            SubmitResponse<State> response = submit("Yes");

            assertThat(resets).containsExactly(TEST_CASE_REFERENCE + "/resumePossessionClaim");
            assertThat(response.getState()).isNull();
            assertThat(response.getErrors()).isNullOrEmpty();
        }

        @Test
        void shouldKeepTheDraftWhenTheUserDeclines() {
            SubmitResponse<State> response = submit("No");

            assertThat(resets).isEmpty();
            assertThat(response.getState()).isNull();
            assertThat(response.getErrors()).isNullOrEmpty();
        }

        @Test
        void shouldRefuseAUserWhoDoesNotUseTheTaskListAndKeepTheDraft() {
            taskListUsed = false;

            SubmitResponse<State> response = submit("Yes");

            assertThat(response.getErrors()).containsExactly(GeneratedPages.NOT_AVAILABLE);
            assertThat(resets).isEmpty();
        }
    }

    @Nested
    @DisplayName("Page saving")
    class PageSavingTests {

        private static final long CASE_REFERENCE = 5678L;

        private CaseDetails<PCSCase, State> details(PCSCase caseData) {
            return CaseDetails.<PCSCase, State>builder().id(CASE_REFERENCE).data(caseData).build();
        }

        @SuppressWarnings("unchecked")
        private MidEvent<PCSCase, State> midEventOf(String pageId) {
            return configuredEvent.getFields().getPagesToMidEvent().get(pageId);
        }

        @Test
        void shouldSaveTheAnswersAfterAPageForAUserWhoHasNoTaskList() {
            // Given
            when(taskListHooks.usesTaskList()).thenReturn(false);
            PCSCase caseData = PCSCase.builder().build();

            // When
            midEventOf("wantToUploadDocuments").handle(details(caseData), null);

            // Then
            verify(draftCaseDataService).patchUnsubmittedEventData(CASE_REFERENCE, caseData, resumePossessionClaim);
        }

        @Test
        void shouldRunThePagesOwnCallbackFirstAndReturnItsResponse() {
            // Given
            when(taskListHooks.usesTaskList()).thenReturn(true);
            PCSCase caseData = PCSCase.builder().build();
            CaseDetails<PCSCase, State> details = details(caseData);
            AboutToStartOrSubmitResponse<PCSCase, State> pageResponse = AboutToStartOrSubmitResponse
                .<PCSCase, State>builder().errors(List.of("A problem")).data(caseData).build();
            when(pageMidEvent.handle(details, null)).thenReturn(pageResponse);

            // When
            AboutToStartOrSubmitResponse<PCSCase, State> response = midEventOf("withHandler").handle(details, null);

            // Then
            assertThat(response).isSameAs(pageResponse);
            verify(pageMidEvent).handle(details, null);
            verify(draftCaseDataService, never()).patchUnsubmittedEventData(anyLong(), any(), any());
        }
    }

    @Nested
    @DisplayName("Start callback tests")
    class StartCallbackTests {

        @Test
        void shouldThrowExceptionIfPropertyAddressNotSet() {
            // Given
            PCSCase caseData = PCSCase.builder()
                .legislativeCountry(WALES)
                .build();

            // When
            Throwable throwable = catchThrowable(() -> callStartHandler(caseData));

            // Then
            assertThat(throwable)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Cannot resume claim without property address already set");
        }

        @Test
        void shouldThrowExceptionIfLegislativeCountryNotSet() {
            // Given
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .build();

            // When
            Throwable throwable = catchThrowable(() -> callStartHandler(caseData));

            // Then
            assertThat(throwable)
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Cannot resume claim without legislative country already set");
        }

        @Test
        void shouldSetClaimantNameFromOrganisationServiceWhenAvailable() {
            // Given
            String orgName = "ACME Org Ltd";
            OrganisationDetailsResponse organisationDetails = OrganisationDetailsResponse.builder()
                .name(orgName)
                .build();
            when(organisationService.getOrganisationDetailsForCurrentUser()).thenReturn(organisationDetails);

            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(WALES)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            ClaimantInformation claimantInformation = updatedCaseData.getClaimantInformation();

            assertThat(claimantInformation.getOrgNameFound()).isEqualTo(YesOrNo.YES);
            assertThat(claimantInformation.getClaimantName()).isEqualTo(orgName);
        }

        @Test
        void shouldSetFlagWhenOrganisationNameNotAvailable() {
            // Given
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(WALES)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            ClaimantInformation claimantInformation = updatedCaseData.getClaimantInformation();

            assertThat(claimantInformation.getOrgNameFound()).isEqualTo(YesOrNo.NO);
            assertThat(claimantInformation.getClaimantName()).isNull();
        }

        @Test
        void shouldCreateContactPreferencesWhenNull() {
            // Given
            String userEmail = "user@test.com";
            when(userDetails.getSub()).thenReturn(userEmail);

            AddressUK organisationAddress = mock(AddressUK.class);
            when(organisationService.getOrganisationAddress(any())).thenReturn(organisationAddress);
            when(addressFormatter.formatMediumAddress(organisationAddress, AddressFormatter.BR_DELIMITER))
                .thenReturn("formatted org address");

            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(WALES)
                .claimantContactPreferences(null)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantContactPreferences()).isNotNull();
            assertThat(updatedCaseData.getClaimantContactPreferences().getClaimantContactEmail()).isEqualTo(userEmail);
        }

        @Test
        void shouldSetOrganisationAddressAndFormattedAddressAndFlagWhenAddressPresent() {
            // Given
            String userEmail = "user@test.com";
            when(userDetails.getSub()).thenReturn(userEmail);

            AddressUK organisationAddress = mock(AddressUK.class);
            when(organisationService.getOrganisationAddress(any())).thenReturn(organisationAddress);

            String formattedOrgAddress = "formatted org address";
            when(addressFormatter.formatMediumAddress(organisationAddress, AddressFormatter.BR_DELIMITER))
                .thenReturn(formattedOrgAddress);

            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(WALES)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantContactPreferences().getOrganisationAddress())
                .isEqualTo(organisationAddress);
            assertThat(updatedCaseData.getClaimantContactPreferences().getFormattedClaimantContactAddress())
                .isEqualTo(formattedOrgAddress);
            assertThat(updatedCaseData.getClaimantContactPreferences().getOrgAddressFound())
                .isEqualTo(YesOrNo.YES);
        }

        @Test
        void shouldSetOrgAddressFoundNoWhenOrganisationAddressNull() {
            // Given
            String userEmail = "user@test.com";
            when(userDetails.getSub()).thenReturn(userEmail);

            when(addressFormatter.formatMediumAddress(null, AddressFormatter.BR_DELIMITER))
                .thenReturn(null);

            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(WALES)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantContactPreferences().getOrganisationAddress()).isNull();
            assertThat(updatedCaseData.getClaimantContactPreferences().getOrgAddressFound())
                .isEqualTo(YesOrNo.NO);
        }

        @ParameterizedTest
        @MethodSource("claimantTypeScenarios")
        void shouldSetClaimantTypeList(LegislativeCountry legislativeCountry,
                                       List<ClaimantType> expectedClaimantTypes) {
            // Given
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(legislativeCountry)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            List<String> actualClaimantTypeCodes = updatedCaseData.getClaimantType().getListItems().stream()
                .map(DynamicStringListElement::getCode)
                .toList();

            List<String> expectedClaimantTypeCodes = expectedClaimantTypes.stream()
                .map(ClaimantType::name)
                .toList();

            assertThat(actualClaimantTypeCodes).isEqualTo(expectedClaimantTypeCodes);
        }

        @ParameterizedTest
        @EnumSource(VerticalYesNo.class)
        void shouldOfferPrivateLandlordWhateverTheFlagSays(VerticalYesNo privateLandlordFlag) {
            // Given
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .featureFlags(FeatureFlags.builder().lrPrivateLandlordMakeAClaimEnabled(privateLandlordFlag).build())
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantType().getListItems())
                .extracting(DynamicStringListElement::getCode)
                .contains(ClaimantType.PRIVATE_LANDLORD.name());
        }

        private static Stream<Arguments> claimantTypeScenarios() {
            return Stream.of(
                arguments(
                    ENGLAND, List.of(
                        ClaimantType.PRIVATE_LANDLORD,
                        ClaimantType.PROVIDER_OF_SOCIAL_HOUSING,
                        ClaimantType.MORTGAGE_LENDER,
                        ClaimantType.OTHER
                    )
                ),
                arguments(
                    WALES, List.of(
                        ClaimantType.PRIVATE_LANDLORD,
                        ClaimantType.COMMUNITY_LANDLORD,
                        ClaimantType.MORTGAGE_LENDER,
                        ClaimantType.OTHER
                    )
                ),
                arguments(SCOTLAND, List.of())
            );
        }

        @ParameterizedTest
        @MethodSource("unsubmittedDataFlagScenarios")
        void shouldHideResumePageOnceSavedAnswersAreLoaded(boolean hasUnsubmittedData, YesOrNo expectedCaseDataFlag) {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(hasUnsubmittedData);

            when(userDetails.getSub()).thenReturn("user@test.com");
            when(addressFormatter.formatMediumAddress(null, AddressFormatter.BR_DELIMITER)).thenReturn(null);

            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getHasUnsubmittedCaseData()).isEqualTo(expectedCaseDataFlag);
            verify(draftCaseDataService).hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim);
        }

        @Test
        void shouldClearTheResumeAnswerForALegalRepresentativeWithSavedAnswers() {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(userDetails.getSub()).thenReturn("user@test.com");

            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .resumeClaimKeepAnswers(YesOrNo.NO)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getResumeClaimKeepAnswers()).isNull();
        }

        @Test
        void shouldUseTheCurrentUsersEmailAndAskThemToConfirmItWhenTheyResumeAColleaguesDraft() {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(userDetails.getSub()).thenReturn("userb@test.com");
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .claimantContactPreferences(ClaimantContactPreferences.builder()
                    .claimantContactEmail("usera@test.com")
                    .isCorrectClaimantContactEmail(VerticalYesNo.YES).build())
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantContactPreferences().getClaimantContactEmail())
                .isEqualTo("userb@test.com");
            assertThat(updatedCaseData.getClaimantContactPreferences().getIsCorrectClaimantContactEmail()).isNull();
        }

        @Test
        void shouldKeepTheConfirmationOfTheContactEmailWhenTheSameUserResumes() {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(userDetails.getSub()).thenReturn("usera@test.com");
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .claimantContactPreferences(ClaimantContactPreferences.builder()
                    .claimantContactEmail("usera@test.com")
                    .isCorrectClaimantContactEmail(VerticalYesNo.YES).build())
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantContactPreferences().getIsCorrectClaimantContactEmail())
                .isEqualTo(VerticalYesNo.YES);
        }

        @Test
        void shouldLeaveTheResumePageForAUserWhoDoesNotUseTheTaskListWhoIsNotACitizen() {
            // Given
            when(taskListHooks.usesTaskList()).thenReturn(false);
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(userDetails.getSub()).thenReturn("user@test.com");
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getHasUnsubmittedCaseData()).isEqualTo(YesOrNo.YES);
        }

        @Test
        void shouldUseTheCurrentUsersContactEmailWhenTheDraftHoldsNone() {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(userDetails.getSub()).thenReturn("colleague@test.com");
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantContactPreferences().getClaimantContactEmail())
                .isEqualTo("colleague@test.com");
        }

        @Test
        void shouldLeaveResumePageForCitizen() {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(userDetails.getSub()).thenReturn("user@test.com");
            when(taskListHooks.usesTaskList()).thenReturn(false);

            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getHasUnsubmittedCaseData()).isEqualTo(YesOrNo.YES);
        }

        @Test
        void shouldKeepTheSavedClaimantTypeChoiceAndRefreshItsOptionsForALegalRepresentative() {
            // Given
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            when(userDetails.getSub()).thenReturn("user@test.com");
            DynamicStringListElement chosen = DynamicStringListElement.builder()
                .code(ClaimantType.PRIVATE_LANDLORD.name()).label("Private landlord").build();
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .claimantType(DynamicStringList.builder().value(chosen).build())
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantType().getValue()).isEqualTo(chosen);
            assertThat(updatedCaseData.getClaimantType().getListItems()).isNotEmpty();
        }

        @Test
        void shouldReplaceTheClaimantTypeForAUserWhoDoesNotUseTheTaskList() {
            // Given
            when(userDetails.getSub()).thenReturn("user@test.com");
            when(taskListHooks.usesTaskList()).thenReturn(false);
            when(draftCaseDataService.hasUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim))
                .thenReturn(true);
            DynamicStringListElement stale = DynamicStringListElement.builder().code("STALE").label("Stale").build();
            PCSCase caseData = PCSCase.builder()
                .propertyAddress(mock(AddressUK.class))
                .legislativeCountry(ENGLAND)
                .claimantType(DynamicStringList.builder().value(stale).build())
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getClaimantType().getValue()).isNull();
        }

        @Test
        void shouldAllocateRegionId() {
            // Given
            Integer regionId = 123;
            Integer locationId = 456;
            doAnswer(invocation -> {
                PCSCase argument = invocation.getArgument(0);
                argument.setCaseManagementLocationNumber(locationId);
                argument.setRegionId(regionId);
                return null;
            }).when(pcsCaseService).allocateRegionId(any(PCSCase.class));
            PCSCase caseData = PCSCase.builder().legislativeCountry(ENGLAND).propertyAddress(mock(AddressUK.class))
                .build();

            // When
            PCSCase updatedCaseData = callStartHandler(caseData);

            // Then
            assertThat(updatedCaseData.getCaseManagementLocationNumber()).isEqualTo(locationId);
            assertThat(updatedCaseData.getRegionId()).isEqualTo(regionId);
        }

        private static Stream<Arguments> unsubmittedDataFlagScenarios() {
            return Stream.of(
                arguments(false, YesOrNo.NO),
                arguments(true, YesOrNo.NO)
            );
        }
    }

    @Nested
    @DisplayName("Save for later submit callback tests")
    class SaveForLaterTests {

        @Test
        void shouldReturnConfirmationScreen() {
            // Given
            PCSCase caseData = PCSCase.builder()
                .completionNextStep(CompletionNextStep.SAVE_IT_FOR_LATER)
                .build();

            // When
            SubmitResponse<State> submitResponse = callSubmitHandler(caseData);

            // Then
            assertThat(submitResponse.getConfirmationBody()).contains("A draft of your claim has been saved");

            verify(notificationService).sendClaimantDraftSavedForLaterEmailNotification(TEST_CASE_REFERENCE, caseData);
        }


        private static final String CONFIRMATION_START = """
            ---
            <div class="govuk-panel govuk-panel--confirmation govuk-!-padding-top-3 govuk-!-padding-bottom-3">
              <span class="govuk-panel__title govuk-!-font-size-36">Claim saved</span>
            </div>

            A draft of your claim has been saved. To sign, submit and pay for your claim:

            """;

        @Test
        void shouldPointUsersOnTheTaskListToTheNextStepsTab() {
            // Given
            when(taskListHooks.usesTaskList()).thenReturn(true);
            PCSCase caseData = PCSCase.builder().completionNextStep(CompletionNextStep.SAVE_IT_FOR_LATER).build();

            // When
            SubmitResponse<State> submitResponse = callSubmitHandler(caseData);

            // Then
            assertThat(submitResponse.getConfirmationBody()).isEqualTo(CONFIRMATION_START + """
                <ol class="govuk-list govuk-list--number">
                <li>Go to the Next steps tab and continue from the task list.</li>
                <li>Choose the ‘Submit and pay for my claim now’ option when asked
                    how you’d like to complete your claim.</li>
                <li>Select the ‘Pay the claim fee’ link on the confirmation screen.</li>
                </ol>
                """);
        }

        @Test
        void shouldKeepTheInstructionsForUsersNotOnTheTaskList() {
            // Given
            when(taskListHooks.usesTaskList()).thenReturn(false);
            PCSCase caseData = PCSCase.builder().completionNextStep(CompletionNextStep.SAVE_IT_FOR_LATER).build();

            // When
            SubmitResponse<State> submitResponse = callSubmitHandler(caseData);

            // Then
            assertThat(submitResponse.getConfirmationBody()).isEqualTo(CONFIRMATION_START + """
                <ol class="govuk-list govuk-list--number">
                <li>Resume your claim.</li>
                <li>Click through the questions.</li>
                <li>Choose the ‘Submit and pay for my claim now’ option when asked
                    how you’d like to complete your claim.</li>
                <li>Select the ‘Pay the claim fee’ link on the confirmation screen.</li>
                </ol>
                """);
        }

        @Test
        void shouldNotClearDraftData() {
            // Given
            PCSCase caseData = PCSCase.builder()
                .completionNextStep(CompletionNextStep.SAVE_IT_FOR_LATER)
                .build();

            // When
            callSubmitHandler(caseData);

            // Then
            verify(draftCaseDataService, never()).deleteUnsubmittedCaseData(anyLong(), any());
            verify(notificationService).sendClaimantDraftSavedForLaterEmailNotification(TEST_CASE_REFERENCE, caseData);
        }
    }

    @Nested
    @DisplayName("Submit and pay callback tests")
    class SubmitAndPayTests {

        @Mock
        private PcsCaseEntity pcsCaseEntity;
        @Mock
        private PartyEntity claimantPartyEntity;

        @BeforeEach
        void setUp() {
            when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
            when(partyService.getPrimaryClaimantPartyEntity(pcsCaseEntity)).thenReturn(claimantPartyEntity);
        }

        @Test
        void shouldCreateMainClaimOnCase() {
            // Given
            stubFeeService();

            PCSCase caseData = PCSCase.builder()
                .completionNextStep(SUBMIT_AND_PAY_NOW)
                .claimantInformation(ClaimantInformation.builder().claimantName("test").build())
                .build();

            // When
            callSubmitHandler(caseData);

            // Then
            verify(pcsCaseService).createMainClaimOnCase(TEST_CASE_REFERENCE, caseData);
        }

        @Test
        void shouldSchedulePaymentTaskWithResponsiblePartyIdAndName() {
            // Given
            stubFeeService();

            PCSCase caseData = PCSCase.builder()
                .completionNextStep(SUBMIT_AND_PAY_NOW)
                .build();

            UUID claimantPartyId = UUID.randomUUID();
            String claimantName = "Some party name";
            when(claimantPartyEntity.getId()).thenReturn(claimantPartyId);
            when(partyService.getPartyName(claimantPartyEntity)).thenReturn(claimantName);

            // When
            callSubmitHandler(caseData);

            // Then
            FeesAndPayTaskData taskData = getScheduledTaskData(FEES_AND_PAY_TASK_DESCRIPTOR);
            assertThat(taskData.getResponsiblePartyId()).isEqualTo(claimantPartyId);
            assertThat(taskData.getResponsiblePartyName()).isEqualTo(claimantName);
        }

        @Test
        void shouldSchedulePaymentTask() {
            // Given
            PCSCase caseData = PCSCase.builder()
                .completionNextStep(SUBMIT_AND_PAY_NOW)
                .claimantInformation(ClaimantInformation.builder().claimantName("test").build())
                .build();

            FeeDetails feeDetails = stubFeeService();
            // When
            callSubmitHandler(caseData);

            // Then
            FeesAndPayTaskData taskData = getScheduledTaskData(FEES_AND_PAY_TASK_DESCRIPTOR);
            assertThat(taskData.getFeeDetails()).isEqualTo(feeDetails);
            assertThat(taskData.getCaseReference()).isEqualTo(TEST_CASE_REFERENCE);
            assertThat(taskData.getCcdCaseNumber()).isEqualTo(String.valueOf(TEST_CASE_REFERENCE));
        }

        @Test
        void shouldNotScheduleAccessCodeTaskOnSubmit() {
            // Given
            stubFeeService();

            PCSCase caseData = PCSCase.builder()
                .completionNextStep(SUBMIT_AND_PAY_NOW)
                .claimantInformation(ClaimantInformation.builder().claimantName("test").build())
                .build();

            // When
            callSubmitHandler(caseData);

            // Then
            ArgumentCaptor<SchedulableInstance<?>> captor = ArgumentCaptor.forClass(SchedulableInstance.class);
            verify(schedulerClient, atLeastOnce()).scheduleIfNotExists(captor.capture());
            boolean accessCodeScheduled = captor.getAllValues().stream()
                .anyMatch(task -> task.getTaskInstance().getTaskName()
                    .equals(ACCESS_CODE_TASK_DESCRIPTOR.getTaskName()));
            assertThat(accessCodeScheduled).isFalse();
        }

        @Test
        void shouldDeleteDraftDataOnSubmitAndPay() {
            // Given
            stubFeeService();

            PCSCase caseData = PCSCase.builder()
                .completionNextStep(SUBMIT_AND_PAY_NOW)
                .claimantInformation(ClaimantInformation.builder().claimantName("test").build())
                .build();

            // When
            callSubmitHandler(caseData);

            // Then
            verify(draftCaseDataService).deleteUnsubmittedCaseData(TEST_CASE_REFERENCE, resumePossessionClaim);
        }

        @Test
        void shouldReturnConfirmationScreen() {
            // Given
            stubFeeService();

            String formattedFee = "some formatted fee";
            when(moneyFormatter.formatFee(CLAIM_FEE_AMOUNT)).thenReturn(formattedFee);

            PCSCase caseData = PCSCase.builder()
                .completionNextStep(CompletionNextStep.SUBMIT_AND_PAY_NOW)
                .claimantInformation(ClaimantInformation.builder().claimantName("test").build())
                .build();

            // When
            SubmitResponse<State> submitResponse = callSubmitHandler(caseData);

            // Then
            assertThat(submitResponse.getConfirmationBody()).contains("You must pay the claim fee of " + formattedFee);
        }

        private FeeDetails stubFeeService() {
            FeeDetails feeDetails = FeeDetails.builder().feeAmount(CLAIM_FEE_AMOUNT).build();
            when(feeService.getFee(FeeType.CASE_ISSUE_FEE))
                .thenReturn(feeDetails);

            return feeDetails;
        }

        @SuppressWarnings("unchecked")
        private <T> T getScheduledTaskData(TaskDescriptor<T> taskDescriptor) {
            ArgumentCaptor<SchedulableInstance<?>> captor = ArgumentCaptor.forClass(SchedulableInstance.class);

            verify(schedulerClient, atLeastOnce()).scheduleIfNotExists(captor.capture());
            List<SchedulableInstance<?>> allTasks = captor.getAllValues();

            String taskName = taskDescriptor.getTaskName();
            Class<T> taskDataClass = taskDescriptor.getDataClass();

            List<T> taskDataList = allTasks.stream()
                .filter(t -> t.getTaskInstance().getTaskName().equals(taskName))
                .map(SchedulableInstance::getTaskInstance)
                .map(TaskInstance::getData)
                .map(taskDataClass::cast)
                .toList();

            if (taskDataList.isEmpty()) {
                throw new AssertionError("No scheduled task found with name " + taskName);
            } else if (taskDataList.size() > 1) {
                throw new AssertionError("Multiple scheduled tasks found with name " + taskName);
            }

            return taskDataList.getFirst();
        }


    }
}

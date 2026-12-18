package uk.gov.hmcts.reform.pcs.ccd.enforcementorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AcceptReject;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationDecisionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WarrantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.WritEntity;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnforcementOrderMediatorTest {

    @Mock
    private FeatureToggleService featureToggleService;

    @InjectMocks
    private EnforcementOrderMediator underTest;

    private PCSCase pcsCase;

    @BeforeEach
    void beforeEach() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)).thenReturn(true);
        pcsCase = PCSCase.builder()
            .enforcementOrder(EnforcementOrder.builder().build())
            .build();
    }

    @Test
    void shouldSetShowConfirmEvictionJourneyToYesWhenBailiffDateExists() {
        // Given
        LocalDateTime bailiffDate = LocalDateTime.parse("2026-04-15T10:00:00");

        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementApplicationEntity(bailiffDate);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        assertEquals(YesOrNo.YES, pcsCase.getShowConfirmEvictionJourney());
        assertNotNull(pcsCase.getConfirmEvictionSummaryMarkup());
        assertTrue(pcsCase.getConfirmEvictionSummaryMarkup().contains("Confirm the eviction date"));
    }

    @Test
    void shouldSetShowConfirmEvictionJourneyToNoWhenBailiffDateIsNull() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementApplicationEntity(null);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        assertEquals(YesOrNo.NO, pcsCase.getShowConfirmEvictionJourney());
        assertNotNull(pcsCase.getConfirmEvictionSummaryMarkup());
        assertTrue(pcsCase.getConfirmEvictionSummaryMarkup().contains("You cannot enforce the order at the moment"));
    }

    @Test
    void shouldFormatBailiffDateCorrectlyInMarkup() {
        // Given
        LocalDateTime bailiffDate = LocalDateTime.parse("2026-05-20T14:30:00");

        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementApplicationEntity(bailiffDate);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        DateTimeFormatter outputFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.UK);
        String expectedDate = bailiffDate.atZone(ZoneId.of("UTC")).format(outputFormatter);
        assertTrue(pcsCase.getConfirmEvictionSummaryMarkup().contains(expectedDate));
    }

    @Test
    void shouldCalculateDeadlineDateAsMinus72HoursFromBailiffDate() {
        // Given
        LocalDateTime bailiffDate = LocalDateTime.parse("2026-05-20T14:30:00");

        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementApplicationEntity(bailiffDate);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        DateTimeFormatter outputFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
        String expectedDeadline = bailiffDate.atZone(ZoneId.of("UTC")).minusHours(72).format(outputFormatter);
        assertTrue(pcsCase.getConfirmEvictionSummaryMarkup().contains(expectedDeadline));
    }

    @Test
    void shouldNotProcessWhenCaseEntityIsNull() {
        // When
        underTest.handleEnforcementRequirements(null, pcsCase);

        // Then
        assertNull(pcsCase.getShowConfirmEvictionJourney());
        assertNull(pcsCase.getConfirmEvictionSummaryMarkup());
    }

    @Test
    void shouldNotLoadEnforcementDataWhenFeatureIsDisabled() {
        // Given
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)).thenReturn(false);

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        verify(pcsCaseEntity, never()).getClaims();
        verify(pcsCaseEntity, never()).getEnforcementApplications();
        assertNull(pcsCase.getShowConfirmEvictionJourney());
        assertNull(pcsCase.getConfirmEvictionSummaryMarkup());
    }

    @Test
    void shouldNotProcessWhenPcsCaseIsNull() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, null);

        // Then
        assertNull(pcsCase.getShowConfirmEvictionJourney());
        assertNull(pcsCase.getConfirmEvictionSummaryMarkup());
    }

    @Test
    void shouldReturnEmptyWhenClaimsListIsNull() {
        // Given
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setClaims(null);

        // When
        var result = underTest.getEnforcementOrder(pcsCaseEntity);

        // Then
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEmptyWhenClaimsListIsEmpty() {
        // Given
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setClaims(new ArrayList<>());

        // When
        var result = underTest.getEnforcementOrder(pcsCaseEntity);

        // Then
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEnforcementOrderWhenFound() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementApplicationEntity(LocalDateTime.now());
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        var result = underTest.getEnforcementOrder(pcsCaseEntity);

        // Then
        assertTrue(result.isPresent());
        assertEquals(enforcementOrderEntity, result.get());
    }

    @Test
    void shouldReturnEmptyWhenEnforcementOrderNotFound() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();

        // When
        var result = underTest.getEnforcementOrder(pcsCaseEntity);

        // Then
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldNotSetMarkupWhenEnforcementOrderNotPresent() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        assertNull(pcsCase.getShowConfirmEvictionJourney());
        assertNull(pcsCase.getConfirmEvictionSummaryMarkup());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("formatDateArguments")
    void formatDate(String testName, LocalDateTime input, String expected) {
        assertThat(underTest.formatDate(input)).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(EnforcementState.class)
    void shouldSelectRiskAssessmentApplicationsOnlyInEligibleStates(EnforcementState state) {
        EnforcementApplicationEntity application = eligibleApplication(SelectEnforcementType.WARRANT);
        application.setState(state);
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));
        boolean eligible = switch (state) {
            case CASE_PROGRESSION, BREATHING_SPACE, AWAITING_ENFORCEMENT_OUTCOME,
                 AWAITING_PROPERTY_VISIT, AWAITING_SCHEDULING, AWAITING_BAILIFF_ALLOCATION,
                 JUDICIAL_REFERRAL, HEARING_READINESS, PREPARE_FOR_HEARING_CONDUCT_HEARING,
                 CLOSED, CASE_STAYED -> true;
            default -> false;
        };

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity).isPresent()).isEqualTo(eligible);
    }

    @ParameterizedTest
    @EnumSource(SelectEnforcementType.class)
    void shouldOnlySelectSubmittedWarrantsForRiskAssessment(SelectEnforcementType type) {
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(eligibleApplication(type)));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity).isPresent())
            .isEqualTo(type == SelectEnforcementType.WARRANT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"missingStatement", "notAccepted", "missingDate"})
    void shouldRequireACompletedAndAcceptedStatementOfTruth(String scenario) {
        EnforcementApplicationEntity application = eligibleApplication(SelectEnforcementType.WARRANT);
        switch (scenario) {
            case "missingStatement" -> application.setStatementOfTruth(null);
            case "notAccepted" -> application.getStatementOfTruth().setAccepted(YesOrNo.NO);
            case "missingDate" -> application.getStatementOfTruth().setCompletedDate(null);
            default -> throw new IllegalArgumentException(scenario);
        }
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();
    }

    @Test
    void shouldNotSelectARiskAssessmentWithoutAnActiveEnforcementApplication() {
        assertThat(underTest.getWarrantApplicationForRiskAssessment(createPcsCaseEntity())).isEmpty();
    }

    @Test
    void shouldNotSelectAnApplicationWithoutAWarrant() {
        EnforcementApplicationEntity application = eligibleApplication(SelectEnforcementType.WARRANT);
        application.setWarrantDetails(null);
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();
    }

    @Test
    void shouldSelectAnExistingWarrantWithoutAPersistedType() {
        EnforcementApplicationEntity application = eligibleApplication(null);
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).containsSame(application);
    }

    @ParameterizedTest
    @ValueSource(strings = {"draft", "writ", "notAccepted", "notGenerated", "discarded"})
    void shouldFindTheEligibleWarrantRegardlessOfOtherApplications(String scenario) {
        EnforcementApplicationEntity warrant = eligibleApplication(SelectEnforcementType.WARRANT);
        EnforcementApplicationEntity other = eligibleApplication(SelectEnforcementType.WARRANT);
        other.getStatementOfTruth().setCompletedDate(LocalDateTime.of(2026, 11, 10, 12, 0));
        switch (scenario) {
            case "draft" -> other.setState(EnforcementState.AWAITING_SUBMISSION_TO_HMCTS);
            case "writ" -> other.setType(SelectEnforcementType.WRIT);
            case "notAccepted" -> other.getWarrantDetails().setEnforcementApplicationDecision(null);
            case "notGenerated" -> other.getDocuments().clear();
            case "discarded" -> other.setState(EnforcementState.DRAFT_DISCARDED);
            default -> throw new IllegalArgumentException(scenario);
        }
        PcsCaseEntity entity = createPcsCaseEntity();
        for (List<EnforcementApplicationEntity> applications :
            List.of(List.of(other, warrant), List.of(warrant, other))) {
            entity.setEnforcementApplications(new LinkedHashSet<>(applications));

            assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).containsSame(warrant);
        }
    }

    @Test
    void shouldSelectTheMostRecentlySubmittedEligibleWarrant() {
        EnforcementApplicationEntity older = eligibleApplication(SelectEnforcementType.WARRANT);
        EnforcementApplicationEntity newer = eligibleApplication(SelectEnforcementType.WARRANT);
        newer.getStatementOfTruth().setCompletedDate(LocalDateTime.of(2026, 11, 10, 12, 0));
        PcsCaseEntity entity = createPcsCaseEntity();
        for (List<EnforcementApplicationEntity> applications : List.of(List.of(older, newer), List.of(newer, older))) {
            entity.setEnforcementApplications(new LinkedHashSet<>(applications));

            assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).containsSame(newer);
            assertThat(underTest.getSubmittedWarrantApplication(entity)).containsSame(newer);
        }
    }

    @Test
    void shouldSelectTheSameWarrantWhenSubmissionDatesMatch() {
        EnforcementApplicationEntity first = eligibleApplication(SelectEnforcementType.WARRANT);
        first.setId(UUID.fromString("00000000-0000-0000-0000-000000000001"));
        EnforcementApplicationEntity second = eligibleApplication(SelectEnforcementType.WARRANT);
        second.setId(UUID.fromString("00000000-0000-0000-0000-000000000002"));
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(new LinkedHashSet<>(List.of(first, second)));
        EnforcementApplicationEntity selected = underTest.getWarrantApplicationForRiskAssessment(entity).orElseThrow();

        entity.setEnforcementApplications(new LinkedHashSet<>(List.of(second, first)));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).containsSame(selected);
    }

    @Test
    void shouldNotUseAWarrantDocumentFromAnotherApplication() {
        EnforcementApplicationEntity accepted = eligibleApplication(SelectEnforcementType.WARRANT);
        accepted.getDocuments().clear();
        EnforcementApplicationEntity notAccepted = eligibleApplication(SelectEnforcementType.WARRANT);
        notAccepted.getWarrantDetails().setEnforcementApplicationDecision(null);
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(new LinkedHashSet<>(List.of(accepted, notAccepted)));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();
    }

    @Test
    void shouldNotTreatAnExistingWritAsAWarrantWhenItsTypeIsMissing() {
        EnforcementApplicationEntity application = eligibleApplication(null);
        application.setWarrantDetails(null);
        application.setWritDetails(WritEntity.builder().build());
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();
    }

    @Test
    void shouldWaitForAcceptanceAndWarrantGenerationAfterPayment() {
        EnforcementApplicationEntity application = eligibleApplication(SelectEnforcementType.WARRANT);
        application.getWarrantDetails().setEnforcementApplicationDecision(null);
        application.getDocuments().clear();
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));

        // Payment has moved the application to CASE_PROGRESSION and the claimant accepted the statement of truth.
        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();

        application.getWarrantDetails().setEnforcementApplicationDecision(
            EnforcementApplicationDecisionEntity.builder().decision(AcceptReject.ACCEPT).build());
        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();

        application.addDocuments(List.of(DocumentEntity.builder().type(DocumentType.RISK_ASSESSMENT).build()));
        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();

        application.addDocuments(List.of(DocumentEntity.builder().type(DocumentType.WARRANT_OF_POSSESSION).build()));
        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).containsSame(application);
    }

    @Test
    void shouldWaitForAcceptanceWhenTheWarrantWasGeneratedFirst() {
        EnforcementApplicationEntity application = eligibleApplication(SelectEnforcementType.WARRANT);
        application.getWarrantDetails().setEnforcementApplicationDecision(null);
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();

        application.getWarrantDetails().setEnforcementApplicationDecision(
            EnforcementApplicationDecisionEntity.builder().decision(AcceptReject.ACCEPT).build());
        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).containsSame(application);
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(AcceptReject.class)
    void shouldRequireCaseworkerAcceptanceEvenWhenTheWarrantIsGenerated(AcceptReject decision) {
        EnforcementApplicationEntity application = eligibleApplication(SelectEnforcementType.WARRANT);
        application.getWarrantDetails().setEnforcementApplicationDecision(
            EnforcementApplicationDecisionEntity.builder().decision(decision).build());
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity).isPresent())
            .isEqualTo(decision == AcceptReject.ACCEPT);
    }

    @ParameterizedTest
    @NullSource
    @EnumSource(value = DocumentType.class, names = {"WRIT_OF_POSSESSION", "RISK_ASSESSMENT"})
    void shouldNotTreatOtherDocumentsAsAGeneratedWarrant(DocumentType documentType) {
        EnforcementApplicationEntity application = eligibleApplication(SelectEnforcementType.WARRANT);
        application.getDocuments().clear();
        application.addDocuments(List.of(DocumentEntity.builder().type(documentType).build()));
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementApplications(Set.of(application));

        assertThat(underTest.getWarrantApplicationForRiskAssessment(entity)).isEmpty();
    }

    private EnforcementApplicationEntity eligibleApplication(SelectEnforcementType type) {
        return EnforcementApplicationEntity.builder().state(EnforcementState.CASE_PROGRESSION)
            .statementOfTruth(StatementOfTruthEntity.builder().accepted(YesOrNo.YES)
                .completedDate(LocalDateTime.of(2026, 10, 10, 12, 0)).build())
            .type(type).warrantDetails(WarrantEntity.builder().enforcementApplicationDecision(
                EnforcementApplicationDecisionEntity.builder().decision(AcceptReject.ACCEPT).build()).build())
            .documents(new ArrayList<>(List.of(
                DocumentEntity.builder().type(DocumentType.WARRANT_OF_POSSESSION).build())))
            .build();
    }

    private static Stream<Arguments> formatDateArguments() {
        return Stream.of(
            Arguments.of("morning time",
                         LocalDateTime.of(2025, 6, 9,  9, 30),
                         "Monday, 9 June 2025 at 9:30am"),
            Arguments.of("afternoon time",
                         LocalDateTime.of(2025, 6, 9, 14,  0),
                         "Monday, 9 June 2025 at 2:00pm"),
            Arguments.of("midnight",
                         LocalDateTime.of(2025, 6, 9,  0,  0),
                         "Monday, 9 June 2025 at 12:00am"),
            Arguments.of("noon",
                         LocalDateTime.of(2025, 6, 9, 12,  0),
                         "Monday, 9 June 2025 at 12:00pm"),
            Arguments.of("single digit day",
                         LocalDateTime.of(2025, 1, 3,  8, 15),
                         "Friday, 3 January 2025 at 8:15am")
        );
    }

    private PcsCaseEntity createPcsCaseEntity() {
        PcsCaseEntity entity = new PcsCaseEntity();
        ClaimEntity claimEntity = new ClaimEntity();
        claimEntity.setId(UUID.randomUUID());
        entity.setClaims(List.of(claimEntity));
        return entity;
    }

    private EnforcementApplicationEntity createEnforcementApplicationEntity(LocalDateTime bailiffDate) {
        EnforcementApplicationEntity entity = new EnforcementApplicationEntity();
        entity.setId(UUID.randomUUID());
        entity.setBailiffDate(bailiffDate);
        return entity;
    }

}

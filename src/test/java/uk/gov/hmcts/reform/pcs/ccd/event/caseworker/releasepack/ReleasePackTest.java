package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.releasepack;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.DisplayContext;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.Field.FieldBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldDocument;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPackFinder;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPackType;
import uk.gov.hmcts.reform.pcs.ccd.service.releasepack.ReleasePackRecipientService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.MAX_PACKS;

@ExtendWith(MockitoExtension.class)
class ReleasePackTest extends BaseEventTest {

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private HeldPackFinder heldPackFinder;
    @Mock
    private PcsCaseEntity pcsCaseEntity;
    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private ReleasePackRecipientService recipientService;
    @InjectMocks
    private ReleasePack releasePack;

    @BeforeEach
    void setUp() {
        setEventUnderTest(releasePack);
    }

    @Test
    void shouldBeAvailableFromIssueOnwards() {
        assertConfiguredForStates(
            State.CASE_ISSUED,
            State.CASE_PROGRESSION,
            State.JUDICIAL_REFERRAL,
            State.HEARING_READINESS,
            State.PREPARE_FOR_HEARING_CONDUCT_HEARING,
            State.BREATHING_SPACE,
            State.DECISION_OUTCOME,
            State.CASE_STAYED,
            State.ALL_FINAL_ORDERS_ISSUED
        );
    }

    @Test
    void shouldOnlyLetHearingCentreStaffRunTheEvent() {
        assertGrants(UserRole.HEARING_CENTRE_TEAM_LEADER, Permission.CRUD);
        assertGrants(UserRole.HEARING_CENTRE_ADMIN, Permission.CRUD);
        assertThat(configuredEvent.getGrants().asMap().entrySet())
            .filteredOn(grant -> grant.getValue().contains(Permission.C))
            .extracting(Map.Entry::getKey)
            .containsExactlyInAnyOrder(UserRole.HEARING_CENTRE_TEAM_LEADER, UserRole.HEARING_CENTRE_ADMIN);
    }

    @Test
    void shouldShowOnlyWhenFlagIsOnAndAPackIsHeld() {
        assertConfiguredShowConditions(
            "featureFlags.releasePackEnabled=\"YES\" AND hasHeldPacks=\"Yes\"");
    }

    @Test
    void shouldBeNamedReleasePack() {
        assertThat(configuredEvent.getName()).isEqualTo("Release Pack");
    }

    @Test
    void shouldAskWhichPacksBeforeWhoTheyGoTo() {
        assertThat(eventFields()
                       .sorted(Comparator.comparingInt(Field::getPageDisplayOrder))
                       .map(Field::getPage)
                       .distinct())
            .containsExactly("releasePackWhichPacks", "releasePackRecipients");
    }

    @Test
    void shouldRequireAPackToBeChosenBeforeContinuing() {
        Field<?, ?, ?, ?> selection = eventFields()
            .filter(field -> "releasePackSelection".equals(field.getId()))
            .findFirst()
            .orElseThrow();

        assertThat(selection.getPage()).isEqualTo("releasePackWhichPacks");
        assertThat(selection.getContext()).isEqualTo(DisplayContext.Mandatory);
    }

    @Test
    void shouldAskForRecipientsOfEachChosenPackSeparately() {
        List<Field<?, ?, ?, ?>> recipients = eventFields()
            .filter(field -> field.getId().matches("releasePack_Pack\\d+Recipients"))
            .toList();

        assertThat(recipients).hasSize(MAX_PACKS);
        assertThat(recipients).allSatisfy(field -> {
            assertThat(field.getPage()).isEqualTo("releasePackRecipients");
            assertThat(field.getContext()).isEqualTo(DisplayContext.Mandatory);
            String slot = field.getId().replaceAll("\\D", "");
            assertThat(field.getShowCondition()).isEqualTo("releasePack_Pack" + slot + "Name=\"*\"");
        });
    }

    @Test
    void shouldHeadEachChosenPacksRecipientsWithItsName() {
        List<Field<?, ?, ?, ?>> headings = eventFields()
            .filter(field -> field.getId().matches("releasePackRecipients-pack\\d+Heading"))
            .toList();

        assertThat(headings).hasSize(MAX_PACKS);
        assertThat(headings).allSatisfy(field -> {
            String slot = field.getId().replaceAll("\\D", "");
            assertThat(field.getPage()).isEqualTo("releasePackRecipients");
            assertThat(field.getLabel()).contains("${releasePack_Pack" + slot + "Name}");
            assertThat(field.getShowCondition()).isEqualTo("releasePack_Pack" + slot + "Name=\"*\"");
        });
    }

    @Test
    void shouldLabelThePackChoiceAsPacksToReleaseForCheckYourAnswers() {
        Field<?, ?, ?, ?> packs = eventFields()
            .filter(field -> "releasePackSelection".equals(field.getId()))
            .findFirst()
            .orElseThrow();

        assertThat(packs.getCaseEventFieldLabel()).isEqualTo("Packs to release");
    }

    @Test
    void shouldCarryHasHeldPacksSoItsRolesCanReadTheShowCondition() {
        Field<?, ?, ?, ?> hasHeldPacks = eventFields()
            .filter(field -> "hasHeldPacks".equals(field.getId()))
            .findFirst()
            .orElseThrow();

        assertThat(hasHeldPacks.getContext()).isEqualTo(DisplayContext.ReadOnly);
        assertThat(hasHeldPacks.getShowCondition()).isEqualTo(ShowConditions.NEVER_SHOW);
    }

    @Test
    void shouldListHeldPacksForSelectionOnStart() {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(true);
        DocumentEntity claimForm = document("Claim form.pdf");
        DocumentEntity genAppForm = document("General application.pdf");
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(heldPackFinder.findHeldPacks(pcsCaseEntity)).thenReturn(List.of(
            new HeldDocument(HeldPackType.CLAIM, claimForm),
            new HeldDocument(HeldPackType.GEN_APP, genAppForm)));

        // When
        PCSCase result = callStartHandler(PCSCase.builder().build());

        // Then
        DynamicMultiSelectStringList selection = result.getReleasePackSelection();
        assertThat(selection.getValue()).isEmpty();
        assertThat(selection.getListItems())
            .extracting(DynamicStringListElement::getCode, DynamicStringListElement::getLabel)
            .containsExactly(
                tuple(claimForm.getId().toString(), "Claim form"),
                tuple(genAppForm.getId().toString(), "General application"));
    }

    @Test
    void shouldLeaveCaseUnchangedOnSubmit() {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(true);

        // When
        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().build());

        // Then
        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getState()).isNull();
    }

    @Test
    void shouldRefuseToStartWhileFlagIsOff() {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(false);
        PCSCase caseData = PCSCase.builder().build();

        // When / Then
        assertThatThrownBy(() -> callStartHandler(caseData))
            .isInstanceOf(CaseAccessException.class)
            .hasMessage(ReleasePack.NOT_AVAILABLE);
        verify(heldPackFinder, never()).findHeldPacks(any());
    }

    @Test
    void shouldRefuseToSubmitWhileFlagIsOff() {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(false);

        // When
        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().build());

        // Then
        assertThat(response.getErrors()).containsExactly(ReleasePack.NOT_AVAILABLE);
    }

    private Stream<Field<?, ?, ?, ?>> eventFields() {
        return configuredEvent.getFields().getFields().stream()
            .map(FieldBuilder::build)
            .map(field -> (Field<?, ?, ?, ?>) field);
    }

    private static DocumentEntity document(String fileName) {
        return DocumentEntity.builder().id(UUID.randomUUID()).fileName(fileName).build();
    }
}

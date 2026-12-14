package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.releasepack;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.BaseEventTest;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPack;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPackFinder;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPackType;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReleasePackTest extends BaseEventTest {

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private HeldPackFinder heldPackFinder;
    @Mock
    private PcsCaseEntity pcsCaseEntity;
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
        assertThat(configuredEvent.getGrants().asMap())
            .allSatisfy((role, permissions) -> {
                if (role != UserRole.HEARING_CENTRE_TEAM_LEADER && role != UserRole.HEARING_CENTRE_ADMIN) {
                    assertThat(permissions).doesNotContain(Permission.C);
                }
            });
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
    void shouldListHeldPacksForSelectionOnStart() {
        // Given
        DocumentEntity claimForm = document("Claim form.pdf");
        DocumentEntity genAppForm = document("General application.pdf");
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(heldPackFinder.findHeldPacks(pcsCaseEntity)).thenReturn(List.of(
            new HeldPack(HeldPackType.CLAIM, claimForm),
            new HeldPack(HeldPackType.GEN_APP, genAppForm)));

        // When
        PCSCase result = callStartHandler(PCSCase.builder().build());

        // Then
        DynamicMultiSelectStringList selection = result.getReleasePackSelection();
        assertThat(selection.getValue()).isEmpty();
        assertThat(selection.getListItems())
            .extracting(DynamicStringListElement::getCode, DynamicStringListElement::getLabel)
            .containsExactly(
                tuple(claimForm.getId().toString(), "Claim form.pdf"),
                tuple(genAppForm.getId().toString(), "General application.pdf"));
    }

    @Test
    void shouldLeaveCaseUnchangedOnSubmit() {
        // When
        SubmitResponse<State> response = callSubmitHandler(PCSCase.builder().build());

        // Then
        assertThat(response.getState()).isNull();
    }

    private static DocumentEntity document(String fileName) {
        return DocumentEntity.builder().id(UUID.randomUUID()).fileName(fileName).build();
    }
}

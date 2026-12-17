package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.releasepack;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlots;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.releasepack.ReleasePackRecipientService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.event.caseworker.releasepack.ReleasePack.NOT_AVAILABLE;

@ExtendWith(MockitoExtension.class)
class WhichPacksPageTest extends BasePageTest {

    private static final DynamicStringListElement CLAIM_PACK =
        DynamicStringListElement.builder().code("claim").label("Claim - Claimant 1").build();

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private ReleasePackRecipientService recipientService;
    @Mock
    private FeatureToggleService featureToggleService;

    @BeforeEach
    void setUp() {
        setPageUnderTest(new WhichPacksPage(pcsCaseService, recipientService, featureToggleService));
    }

    @Test
    void shouldRefuseToContinueWhileFlagIsOff() {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(false);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(packsChosen());

        // Then
        assertThat(response.getErrors()).containsExactly(NOT_AVAILABLE);
        verifyNoInteractions(pcsCaseService, recipientService);
    }

    @Test
    void shouldFillTheRecipientSlotsWhileFlagIsOn() {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(true);
        PCSCase caseData = packsChosen();
        ClaimEntity claim = mock(ClaimEntity.class);
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(pcsCaseEntity.getMainClaim()).thenReturn(claim);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        List<DynamicStringListElement> recipients = List.of(
            DynamicStringListElement.builder().code("party").label("Jo Bloggs (Defendant)").build());
        when(recipientService.fitsInSlots(any(), any())).thenReturn(true);
        when(recipientService.recipients(claim)).thenReturn(recipients);
        ReleasePackSlots slots = new ReleasePackSlots();
        when(recipientService.slots(List.of(CLAIM_PACK), List.of(CLAIM_PACK), null, recipients)).thenReturn(slots);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData);

        // Then
        assertThat(response.getErrors()).isNullOrEmpty();
        assertThat(response.getData().getReleasePackSlots()).isSameAs(slots);
    }

    @Test
    void shouldRefuseMorePacksThanThereAreSlots() {
        // Given
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(true);
        when(recipientService.fitsInSlots(any(), any())).thenReturn(false);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(packsChosen());

        // Then
        assertThat(response.getErrors()).containsExactly(WhichPacksPage.TOO_MANY_PACKS);
        verify(recipientService, never()).slots(any(), any(), any(), any());
    }

    private static PCSCase packsChosen() {
        return PCSCase.builder()
            .releasePackSelection(DynamicMultiSelectStringList.builder()
                                      .value(List.of(CLAIM_PACK))
                                      .listItems(List.of(CLAIM_PACK))
                                      .build())
            .build();
    }
}

package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldDocument;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPackFinder;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPackType;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class HeldPacksViewTest {

    @Mock
    private FeatureToggleService featureToggleService;
    @Mock
    private HeldPackFinder heldPackFinder;
    @Mock
    private PcsCaseEntity pcsCaseEntity;

    private HeldPacksView underTest;

    @BeforeEach
    void setUp() {
        underTest = new HeldPacksView(featureToggleService, heldPackFinder);
    }

    @Test
    void shouldSetHasHeldPacksWhenAPackIsHeld() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(true);
        when(heldPackFinder.findHeldPacks(pcsCaseEntity))
            .thenReturn(List.of(new HeldDocument(HeldPackType.CLAIM, DocumentEntity.builder().build())));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        assertThat(pcsCase.getHasHeldPacks()).isEqualTo(YesOrNo.YES);
    }

    @Test
    void shouldGiveTheCaseAnEmptyRecipientsListSoTickingRecipientsIsAnUpdate() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(true);
        when(heldPackFinder.findHeldPacks(pcsCaseEntity)).thenReturn(List.of());

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        assertThat(pcsCase.getReleasePackRecipients()).isEmpty();
    }

    @Test
    void shouldClearHasHeldPacksWhenNothingIsHeld() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(true);
        when(heldPackFinder.findHeldPacks(pcsCaseEntity)).thenReturn(List.of());

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        assertThat(pcsCase.getHasHeldPacks()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldHideTheEventRatherThanFailTheCaseLoadWhenHeldPacksCannotBeFound() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(true);
        when(heldPackFinder.findHeldPacks(pcsCaseEntity))
            .thenThrow(new IllegalStateException("No claimants found for claim"));

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        assertThat(pcsCase.getHasHeldPacks()).isEqualTo(YesOrNo.NO);
    }

    @Test
    void shouldNotLookForHeldPacksWhileFlagIsOff() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();
        when(featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)).thenReturn(false);

        // When
        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        // Then
        assertThat(pcsCase.getHasHeldPacks()).isEqualTo(YesOrNo.NO);
        verify(heldPackFinder, never()).findHeldPacks(any());
    }
}

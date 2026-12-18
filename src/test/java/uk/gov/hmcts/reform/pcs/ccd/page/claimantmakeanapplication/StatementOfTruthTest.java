package uk.gov.hmcts.reform.pcs.ccd.page.claimantmakeanapplication;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StatementOfTruthTest extends BasePageTest {

    @Mock
    private PcsCaseService pcsCaseService;
    @Mock
    private PartyService partyService;

    private ClaimEntity claim;

    @BeforeEach
    void setUp() {
        setPageUnderTest(new StatementOfTruth(pcsCaseService, partyService));

        claim = new ClaimEntity();
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(pcsCaseService.loadCase(TEST_CASE_REFERENCE)).thenReturn(pcsCaseEntity);
        when(pcsCaseEntity.getClaims()).thenReturn(List.of(claim));
        lenient().when(partyService.isActive(any()))
            .thenAnswer(invocation -> !invocation.<PartyEntity>getArgument(0).isRemoved());
    }

    @Test
    void shouldSetClaimantPartyIdAsApplicantId() {
        // Given
        PartyEntity claimant = party(false);
        claim.addParty(party(false), PartyRole.DEFENDANT);
        claim.addParty(claimant, PartyRole.CLAIMANT);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData());

        // Then
        assertThat(response.getData().getXuiGenAppRequest().getApplicantPartyId())
            .isEqualTo(claimant.getId().toString());
    }

    @Test
    void shouldSetTheFirstClaimantStillOnTheCaseAsApplicantWhenTheFirstHasBeenRemoved() {
        // Given
        PartyEntity removedClaimant = party(true);
        PartyEntity remainingClaimant = party(false);
        claim.addParty(removedClaimant, PartyRole.CLAIMANT);
        claim.addParty(remainingClaimant, PartyRole.CLAIMANT);

        // When
        AboutToStartOrSubmitResponse<PCSCase, State> response = callMidEventHandler(caseData());

        // Then
        assertThat(response.getData().getXuiGenAppRequest().getApplicantPartyId())
            .isEqualTo(remainingClaimant.getId().toString());
    }

    private static PartyEntity party(boolean removed) {
        return PartyEntity.builder().id(UUID.randomUUID()).removed(removed).build();
    }

    private static PCSCase caseData() {
        return PCSCase.builder()
            .xuiGenAppRequest(XuiGenAppRequest.builder().build())
            .build();
    }
}

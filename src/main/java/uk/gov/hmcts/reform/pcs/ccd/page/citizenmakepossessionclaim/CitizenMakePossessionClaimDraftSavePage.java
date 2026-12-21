package uk.gov.hmcts.reform.pcs.ccd.page.citizenmakepossessionclaim;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService.ClaimCreatorAccess;
import uk.gov.hmcts.reform.pcs.exception.DraftVersionConflictException;
import uk.gov.hmcts.reform.pcs.notify.service.PrivateLandlordClaimEmailService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.event.CitizenMakePossessionClaim.DRAFT_CHANGED;

@Slf4j
@Component
@AllArgsConstructor
public class CitizenMakePossessionClaimDraftSavePage implements CcdPageConfiguration {

    public static final String PAGE_ID = "citizenMakePossessionClaimDraftSavePage";
    public static final String SAVE_FAILED = "We couldn't save your claim. Please try again or contact support.";

    private final CitizenPossessionClaimCaseService citizenPossessionClaimCaseService;
    private final PrivateLandlordClaimEmailService privateLandlordClaimEmailService;
    private final SecurityContextService securityContextService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder.page(PAGE_ID, this::midEvent)
            .pageLabel("Citizen make a claim")
            .label(PAGE_ID + "-info", "Placeholder page to save draft data via mid event");
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                  CaseDetails<PCSCase, State> detailsBefore) {
        long caseReference = details.getId();
        try {
            ClaimCreatorAccess access = citizenPossessionClaimCaseService.accessAsClaimCreator(caseReference);
            if (access.isRefused()) {
                return error(access.error());
            }
            PcsCaseEntity pcsCaseEntity = access.pcsCase();

            CitizenPossessionClaim claim = CitizenPossessionClaimCaseService.withCaseCountry(
                Optional.ofNullable(details.getData().getCitizenPossessionClaim())
                    .orElseGet(() -> CitizenPossessionClaim.builder().build()),
                pcsCaseEntity);

            Long savedVersion = citizenPossessionClaimCaseService.saveDraft(caseReference, claim);
            if (claim.getSaveForLater() == VerticalYesNo.YES) {
                emailSavedForLater(pcsCaseEntity, claim);
            }

            CitizenPossessionClaim saved = CitizenPossessionClaimCaseService.withoutServerOwnedFields(claim);
            saved.setPropertyAddress(citizenPossessionClaimCaseService.caseAddress(pcsCaseEntity));
            saved.setDraftVersion(savedVersion);

            return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
                .data(PCSCase.builder().citizenPossessionClaim(saved).build())
                .build();
        } catch (DraftVersionConflictException e) {
            log.warn("Rejecting citizen claim draft save for case {}: {}", caseReference, e.getMessage());
            return error(DRAFT_CHANGED);
        } catch (Exception e) {
            log.error("Failed to save citizen claim draft for case {}", caseReference, e);
            return error(SAVE_FAILED);
        }
    }

    private void emailSavedForLater(PcsCaseEntity pcsCaseEntity, CitizenPossessionClaim claim) {
        try {
            privateLandlordClaimEmailService.sendClaimSavedForLater(
                pcsCaseEntity, claim, securityContextService.getCurrentUserDetails());
        } catch (Exception e) {
            log.error("Failed to send the saved for later email for citizen claim case {}",
                pcsCaseEntity.getCaseReference(), e);
        }
    }

    private static AboutToStartOrSubmitResponse<PCSCase, State> error(String message) {
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder()
            .errors(List.of(message))
            .build();
    }
}

package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Event.EventBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ClaimantTypeOptions;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanDailyRent;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanParties;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanProperty;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanRent;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanTenancy;
import uk.gov.hmcts.reform.pcs.ccd.page.paperscan.ReviewScanTenancyWales;
import uk.gov.hmcts.reform.pcs.exception.ScanStillBeingReadException;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanPrefillService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanReviewService;

import java.util.List;
import java.util.Optional;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.reviewScanExtraction;

/**
 * A caseworker checks and corrects what was read from the scan, then submits the claim. The claim goes to
 * {@link State#PENDING_CASE_ISSUED}, where a claim made through the service waits once it is submitted. It is also
 * available while the scan is still being read, so that a case whose extraction never finishes is not stuck.
 */
@Component
@RequiredArgsConstructor
public class ReviewScanExtraction implements CCDConfig<PCSCase, State, UserRole> {

    static final String ALREADY_REVIEWED = "This claim has already been reviewed";

    private final PaperScanService paperScanService;
    private final ScanPrefillService scanPrefillService;
    private final ScanReviewService scanReviewService;
    private final ReviewScanProperty reviewScanProperty;
    private final ReviewScanParties reviewScanParties;
    private final ReviewScanRent reviewScanRent;
    private final ReviewScanDailyRent reviewScanDailyRent;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        EventBuilder<PCSCase, UserRole, State> eventBuilder = configBuilder
            .decentralisedEvent(reviewScanExtraction.name(), this::submit, this::start)
            .forStates(State.AWAITING_SCAN_EXTRACTION, State.AWAITING_SCAN_REVIEW)
            .name("Review scan extraction")
            .description("Check the claim details read from the scan, then submit the claim")
            .showSummary()
            .endButtonLabel("Submit claim")
            .grant(Permission.CRU, CASEWORKER_ROLES)
            .grantHistoryOnly(JUDICIAL_HISTORY_ROLES);

        new PageBuilder(eventBuilder)
            .add(reviewScanProperty)
            .add(reviewScanParties)
            .add(new ReviewScanTenancy())
            .add(new ReviewScanTenancyWales())
            .add(reviewScanRent)
            .add(reviewScanDailyRent);
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        PCSCase caseData = eventPayload.caseData();
        Optional<PaperScanSnapshot> scan = paperScanService.findSnapshot(eventPayload.caseReference());
        if (scan.map(found -> !found.status().isExtractionFinished()).orElse(false)) {
            throw new ScanStillBeingReadException();
        }
        scan.ifPresent(found -> scanPrefillService.prefill(caseData, found));
        caseData.setClaimantType(ClaimantTypeOptions.forCountry(caseData.getLegislativeCountry(), null));
        return caseData;
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        if (!scanReviewService.applyReviewedClaim(eventPayload.caseReference(), eventPayload.caseData())) {
            return SubmitResponse.<State>builder().errors(List.of(ALREADY_REVIEWED)).build();
        }

        return SubmitResponse.<State>builder()
            .state(State.PENDING_CASE_ISSUED)
            .confirmationBody("""
                ---
                <h3>What happens next</h3>

                The claim has been submitted and is waiting to be issued.
                """)
            .build();
    }
}

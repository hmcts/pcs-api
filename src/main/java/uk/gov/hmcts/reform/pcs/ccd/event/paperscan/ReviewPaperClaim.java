package uk.gov.hmcts.reform.pcs.ccd.event.paperscan;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalEventId;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalStartResponse;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitRequest;
import uk.gov.hmcts.ccd.sdk.api.external.ExternalSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewStart;

import java.util.List;

/**
 * The caseworker who created a paper case checks and corrects what was read from the scan in pcs-frontend, then
 * submits the claim, which goes to {@link State#PENDING_CASE_ISSUED} where a claim made through the service waits once
 * it is submitted. The case is a paper case when it has a scan, and the review only opens once the scan has been
 * read or could not be.
 */
@Component
@RequiredArgsConstructor
public class ReviewPaperClaim implements CCDConfig<PCSCase, State, UserRole> {

    public static final ExternalEventId<PaperClaimReviewStart, PaperClaimReviewRequest> REVIEW_PAPER_CLAIM =
        ExternalEventId.of("ext:reviewPaperClaim", PaperClaimReviewStart.class, PaperClaimReviewRequest.class);

    private final PaperClaimReviewService reviewService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        configBuilder
            .externalEvent(REVIEW_PAPER_CLAIM, this::submit)
            .forStates(State.AWAITING_SUBMISSION_TO_HMCTS)
            .name("Review paper claim")
            .showCondition(ShowConditions.PAPER_CLAIM)
            .grant(Permission.CRU, UserRole.CREATOR)
            .onStart(this::start);
    }

    ExternalStartResponse<PaperClaimReviewStart> start(ExternalStartRequest start) {
        return ExternalStartResponse.started(reviewService.start(start.caseReference()));
    }

    ExternalSubmitResponse<State> submit(ExternalSubmitRequest<PaperClaimReviewRequest> submit) {
        List<String> errors = reviewService.submit(submit.caseReference(), submit.payload());
        if (!errors.isEmpty()) {
            return ExternalSubmitResponse.rejected(errors.toArray(String[]::new));
        }
        return ExternalSubmitResponse.<State>accepted("Paper claim reviewed", "Reviewed a claim made from a paper scan")
            .movingTo(State.PENDING_CASE_ISSUED);
    }
}

package uk.gov.hmcts.reform.pcs.ccd.event;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.exception.ScanNotFoundException;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.CaseworkerRoles.CASEWORKER_ROLES;
import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.JudicialHistoryRoles.JUDICIAL_HISTORY_ROLES;

/**
 * A caseworker creates a case from a paper claim they uploaded and reviewed in pcs-frontend. The event id starts with
 * {@code ext:} so that Manage Case sends the caseworker to pcs-frontend to create the case. The case is created from
 * the answers saved on the scan, which the creation checks again, and goes to
 * {@link State#PENDING_CASE_ISSUED}, where a claim made through the service waits once it is submitted.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class CreateCaseFromPaper implements CCDConfig<PCSCase, State, UserRole> {

    public static final String EVENT_ID = "ext:createCaseFromPaper";

    static final String UNKNOWN_SCAN = "The paper scan could not be found";

    private final PaperClaimReviewService reviewService;
    private final SecurityContextService securityContextService;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        new PageBuilder(configBuilder
                .decentralisedEvent(EVENT_ID, this::submit)
                .initialState(State.PENDING_CASE_ISSUED)
                .name("Create case from paper")
                .description("Create a case from a scanned paper claim")
                .grant(Permission.CRU, CASEWORKER_ROLES)
                .grantHistoryOnly(JUDICIAL_HISTORY_ROLES))
            .page("createCaseFromPaper")
            .optional(PCSCase::getPaperScanId, ShowConditions.NEVER_SHOW);
    }

    SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        List<String> errors = createCase(eventPayload);
        return errors.isEmpty() ? SubmitResponse.defaultResponse()
            : SubmitResponse.<State>builder().errors(errors).build();
    }

    private List<String> createCase(EventPayload<PCSCase, State> eventPayload) {
        String paperScanId = eventPayload.caseData().getPaperScanId();
        if (paperScanId == null) {
            return List.of(UNKNOWN_SCAN);
        }
        UUID scanId;
        try {
            scanId = UUID.fromString(paperScanId);
        } catch (IllegalArgumentException e) {
            return List.of(UNKNOWN_SCAN);
        }
        try {
            return reviewService.createCase(eventPayload.caseReference(), scanId,
                                            securityContextService.getCurrentUserId());
        } catch (ScanNotFoundException e) {
            log.warn("Paper scan {} not found for the case being created", scanId);
            return List.of(UNKNOWN_SCAN);
        }
    }
}

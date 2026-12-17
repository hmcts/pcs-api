package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.assigncase;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.AboutToStartOrSubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.BailiffDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService;
import uk.gov.hmcts.reform.pcs.ccd.type.StaffUser;
import uk.gov.hmcts.reform.pcs.exception.BailiffAssignmentException;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;

import java.util.List;

import static uk.gov.hmcts.reform.pcs.ccd.ShowConditions.NEVER_SHOW;

@Component
@RequiredArgsConstructor
public class FindBailiff implements CcdPageConfiguration {

    public static final String LOOKUP_FAILED = "We could not retrieve the bailiff's details. Try again.";

    private final BailiffAssignmentService assignmentService;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        pageBuilder.page("findBailiff", this::midEvent)
            .pageLabel("Find the bailiff’s name")
            .readonlyNoSummary(PCSCase::getBailiffAssignmentApplicationId, NEVER_SHOW).retainHiddenValue()
            .complex(PCSCase::getBailiffDetails)
                .mandatory(BailiffDetails::getName)
                .complex(BailiffDetails::getName)
                    .mandatory(StaffUser::getIdamId)
                    .done()
                .readonly(BailiffDetails::getEmail)
                .done();
    }

    private AboutToStartOrSubmitResponse<PCSCase, State> midEvent(CaseDetails<PCSCase, State> details,
                                                                CaseDetails<PCSCase, State> before) {
        PCSCase caseData = details.getData();
        try {
            assignmentService.refresh(details.getId(), caseData);
            return AboutToStartOrSubmitResponse.<PCSCase, State>builder().data(caseData).build();
        } catch (BailiffAssignmentException ex) {
            return error(caseData, ex.getMessage());
        } catch (StaffLookupException ex) {
            return error(caseData, LOOKUP_FAILED);
        }
    }

    private static AboutToStartOrSubmitResponse<PCSCase, State> error(PCSCase caseData, String message) {
        return AboutToStartOrSubmitResponse.<PCSCase, State>builder().data(caseData)
            .errors(List.of(message)).build();
    }
}

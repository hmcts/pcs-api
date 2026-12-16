package uk.gov.hmcts.reform.pcs.ccd.page.caseworker.assigncase;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.BailiffDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.AllocatedBailiff;
import uk.gov.hmcts.reform.pcs.ccd.page.BasePageTest;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.BailiffAssignmentService;
import uk.gov.hmcts.reform.pcs.ccd.type.StaffUser;
import uk.gov.hmcts.reform.pcs.exception.BailiffAssignmentException;
import uk.gov.hmcts.reform.pcs.exception.StaffLookupException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class FindBailiffTest extends BasePageTest {

    @Mock
    private BailiffAssignmentService service;

    @BeforeEach
    void setUp() {
        setPageUnderTest(new FindBailiff(service));
    }

    @Test
    void continueReturnsTheAutomaticallyRetrievedEmail() {
        var data = PCSCase.builder().bailiffDetails(new BailiffDetails(new StaffUser("selected-id"), null)).build();
        when(service.refresh(TEST_CASE_REFERENCE, data)).thenAnswer(invocation -> {
            data.getBailiffDetails().setEmail("alex@example.test");
            return new AllocatedBailiff("selected-id", "Alex", "Smith", "alex@example.test");
        });
        var response = callMidEventHandler(data);
        assertThat(response.getData().getBailiffDetails().getEmail()).isEqualTo("alex@example.test");
        assertThat(response.getErrors()).isNullOrEmpty();
    }

    @Test
    void missingSelectionPreventsProgressionWithAValidationError() {
        var data = PCSCase.builder().build();
        when(service.refresh(TEST_CASE_REFERENCE, data))
            .thenThrow(new BailiffAssignmentException(BailiffAssignmentService.SELECT_BAILIFF));
        var response = callMidEventHandler(data);
        assertThat(response.getErrors()).containsExactly("Select a bailiff");
        assertThat(response.getData()).isSameAs(data);
    }

    @Test
    void rdFailureShowsARetryMessageWithoutExposingTheUpstreamError() {
        var data = PCSCase.builder().build();
        when(service.refresh(TEST_CASE_REFERENCE, data)).thenThrow(new StaffLookupException("sensitive details"));
        assertThat(callMidEventHandler(data).getErrors()).containsExactly(FindBailiff.LOOKUP_FAILED);
    }
}

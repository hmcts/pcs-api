package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.renderer.tabs.RiskAssessmentRenderer;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;

@ExtendWith(MockitoExtension.class)
class RiskAssessmentViewTest {

    private static final long CASE_REFERENCE = 1234L;

    @Mock
    private RiskAssessmentRenderer renderer;
    @Mock
    private EnforcementShowConditionsView enforcementShowConditionsView;
    @Mock
    private UserRoleService userRoleService;

    @InjectMocks
    private RiskAssessmentView underTest;

    private final PCSCase pcsCase = PCSCase.builder().build();
    private final PcsCaseEntity entity = PcsCaseEntity.builder().caseReference(CASE_REFERENCE).build();

    // TODO: Add tests

}

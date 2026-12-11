package uk.gov.hmcts.reform.pcs.ccd.event.respondpossessionclaim.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.view.NoticeOfPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentArrearsView;
import uk.gov.hmcts.reform.pcs.ccd.view.RentDetailsView;
import uk.gov.hmcts.reform.pcs.ccd.view.TenancyLicenceView;

import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.markPrivateLandlordClaim;

/**
 * Loads the claimant's answers on the claim from the case, because the start payload of a defendant role is filtered
 * and lacks some of them. These are the claimant's answers, never the defendant's.
 */
@Component
@RequiredArgsConstructor
public class ClaimantProvidedCaseFieldsHydrator {

    private final TenancyLicenceView tenancyLicenceView;
    private final NoticeOfPossessionView noticeOfPossessionView;
    private final RentDetailsView rentDetailsView;
    private final RentArrearsView rentArrearsView;

    public void hydrate(PCSCase pcsCase, PcsCaseEntity caseEntity) {
        pcsCase.setLegislativeCountry(caseEntity.getLegislativeCountry());
        markPrivateLandlordClaim(pcsCase, caseEntity);
        tenancyLicenceView.setCaseFields(pcsCase, caseEntity);
        noticeOfPossessionView.setCaseFields(pcsCase, caseEntity);
        rentDetailsView.setCaseFields(pcsCase, caseEntity);
        rentArrearsView.setCaseFields(pcsCase, caseEntity);
    }
}

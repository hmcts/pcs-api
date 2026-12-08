package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.ClaimantInformationTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper;

import java.util.Optional;

import static uk.gov.hmcts.ccd.sdk.type.YesOrNo.NO;

@Component
public class ClaimantInformationTabDetailsBuilder {

    public ClaimantInformationTabDetails createSummaryClaimantTabDetails(PCSCase pcsCase) {
        String claimantName = getSummaryClaimantName(pcsCase);
        if (claimantName == null) {
            return null;
        }

        return ClaimantInformationTabDetails.builder()
            .claimantName(claimantName)
            .build();
    }

    private String getSummaryClaimantName(PCSCase pcsCase) {
        Optional<String> clientName = ClientClaimantDetails.forClient(pcsCase).map(ClientClaimantDetails::displayName);
        if (clientName.isPresent()) {
            return clientName.get();
        }

        ClaimantInformation claimantInformation = pcsCase.getClaimantInformation();
        boolean forClient = ClaimMadeFor.isForClient(pcsCase.getClaimMadeFor());
        if (claimantInformation != null && !forClient) {
            if (claimantInformation.getOrgNameFound() == NO) {
                return claimantInformation.getFallbackClaimantName();
            }

            if (claimantInformation.getIsClaimantNameCorrect() == VerticalYesNo.NO) {
                return claimantInformation.getOverriddenClaimantName();
            }

            if (claimantInformation.getClaimantName() != null) {
                return claimantInformation.getClaimantName();
            }
        }

        if (CollectionUtils.isEmpty(pcsCase.getAllClaimants())) {
            return null;
        }

        return PartyDisplayMapper.displayName(pcsCase.getAllClaimants().getFirst().getValue());
    }
}

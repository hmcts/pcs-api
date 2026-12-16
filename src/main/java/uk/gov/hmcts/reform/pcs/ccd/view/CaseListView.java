package uk.gov.hmcts.reform.pcs.ccd.view;

import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper;

import java.util.List;
import java.util.stream.Collectors;

@Component
public class CaseListView {

    private static final String PERSON_UNKNOWN = "persons unknown";

    public void setCaseFields(PCSCase pcsCase) {
        setClaimantNames(pcsCase);
        setDefendantNames(pcsCase);
        setPostCode(pcsCase);
    }

    private void setClaimantNames(PCSCase pcsCase) {
        List<ListValue<Party>> claimants = pcsCase.getAllClaimants();

        if (!CollectionUtils.isEmpty(claimants)) {
            pcsCase.setClaimantNames(PartyDisplayMapper.displayName(claimants.getFirst().getValue()));
        }
    }

    private void setDefendantNames(PCSCase pcsCase) {
        List<ListValue<Party>> defendants = pcsCase.getAllDefendants();
        if (CollectionUtils.isEmpty(defendants)) {
            return;
        }

        String names = defendants.stream()
            .limit(2)
            .map(ListValue::getValue)
            .map(this::getDefendantName)
            .collect(Collectors.joining(", "));

        if (defendants.size() > 2) {
            names += " and Others";
        }

        pcsCase.setDefendantNames(names);
    }

    private String getDefendantName(Party defendant) {
        if (defendant.getNameKnown() == VerticalYesNo.YES) {
            return defendant.getLastName();
        }

        return PERSON_UNKNOWN;
    }

    private void setPostCode(PCSCase pcsCase) {
        AddressUK address = pcsCase.getPropertyAddress();
        if (address != null) {
            pcsCase.setPostCode(address.getPostCode());
        }
    }
}

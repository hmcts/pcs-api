package uk.gov.hmcts.reform.pcs.ccd.service.form;

import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.util.PersonNames;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.isPopulated;

/**
 * Resolves the postal address and display name a party should be written to, shared by the
 * access-code letter and the bulk-print coversheet so the envelope always matches the enclosed form.
 */
@Service
public class RecipientAddressResolver {

    // Welsh text supplied by WLU via Jira: never edit or translate.
    public static final String PERSONS_UNKNOWN_WELSH = "Unigolion yn anhysbys";
    private static final String PERSONS_UNKNOWN = "Persons unknown";

    public AddressEntity resolvePostalAddress(PartyEntity party, PartyRole role, AddressEntity propertyAddress) {
        if (role == PartyRole.CLAIMANT) {
            return party.getAddress();
        }
        return confirmedOwnAddress(party) ? party.getAddress() : propertyAddress;
    }

    public String resolveDisplayName(PartyEntity party) {
        return resolveDisplayName(party, false);
    }

    public String resolveDisplayName(PartyEntity party, boolean welsh) {
        if (isPopulated(party.getOrgName())) {
            return party.getOrgName();
        }
        if (isPersonsUnknown(party)) {
            return welsh ? PERSONS_UNKNOWN_WELSH : PERSONS_UNKNOWN;
        }
        return PersonNames.joinName(party.getFirstName(), party.getLastName());
    }

    public boolean isPersonsUnknown(PartyEntity party) {
        if (isPopulated(party.getOrgName())) {
            return false;
        }
        return party.getNameKnown() == VerticalYesNo.NO
            || PersonNames.joinName(party.getFirstName(), party.getLastName()).isBlank();
    }

    private boolean confirmedOwnAddress(PartyEntity party) {
        return party.getAddressKnown() == VerticalYesNo.YES
            && party.getAddressSameAsProperty() != VerticalYesNo.YES
            && party.getAddress() != null;
    }
}

package uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty;

import lombok.AllArgsConstructor;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.PartyType;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.UpdatePartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;

import java.util.UUID;

import static org.apache.commons.lang3.StringUtils.isNotBlank;

@Service
@AllArgsConstructor
public class UpdatePartyService {

    public static final String PARTY_UPDATED_ERROR =
        "This party has been updated by someone else. Start Manage parties again to see the latest details.";

    private final PartyService partyService;
    private final PartyRepository partyRepository;
    private final AddressMapper addressMapper;

    @Transactional
    public void updateParty(UpdatePartyDetails updatePartyDetails, long caseReference) {
        UUID partyId = updatePartyDetails.getPartyToUpdate().getValueCode();
        PartyEntity partyEntity = partyService.getPartyEntityById(partyId, caseReference);
        if (updatePartyDetails.getPartyVersion() == null
            || !updatePartyDetails.getPartyVersion().equals(partyEntity.getVersion())) {
            throw new OptimisticLockingFailureException(PARTY_UPDATED_ERROR);
        }

        AddressUK address = updatePartyDetails.getAddress();
        partyEntity.setAddressKnown(VerticalYesNo.from(address != null));
        partyEntity.setAddress(address != null ? addressMapper.toAddressEntityAndNormalise(address) : null);

        String phoneNumber = updatePartyDetails.getPhoneNumber();
        partyEntity.setPhoneNumberProvided(VerticalYesNo.from(isNotBlank(phoneNumber)));
        partyEntity.setPhoneNumber(phoneNumber);
        partyEntity.setEmailAddress(updatePartyDetails.getEmail());

        if (updatePartyDetails.getPartyType() == PartyType.DEFENDANT) {
            partyEntity.setDateOfBirth(updatePartyDetails.getDateOfBirth().orElse(null));
        }

        partyRepository.saveAndFlush(partyEntity);
    }
}

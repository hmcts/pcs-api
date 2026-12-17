package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.SelectedDefendantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.Collections;
import java.util.List;
import java.util.UUID;

@AllArgsConstructor
@Component
public class SelectedDefendantsMapper {

    private final PartyRepository partyRepository;

    public List<SelectedDefendantEntity> mapToEntities(EnforcementApplicationEntity enforcementOrderEntity,
                                                       EnforcementOrder enforcementOrder) {

        RawWarrantDetails rawWarrantDetails = enforcementOrder.getRawWarrantDetails();
        DynamicMultiSelectStringList selectedDefendants =
            rawWarrantDetails == null ? null : rawWarrantDetails.getSelectedDefendants();

        if (selectedDefendants == null || selectedDefendants.getValue() == null) {
            return Collections.emptyList();
        }

        List<UUID> selectedIds = selectedDefendants.getValue()
            .stream()
            .map(DynamicStringListElement::getCode)
            .map(UUID::fromString)
            .toList();

        List<PartyEntity> parties = partyRepository.findAllById(selectedIds);

        return parties.stream()
            .map(party -> SelectedDefendantEntity.builder()
                .enfApplication(enforcementOrderEntity)
                .party(party)
                .build()
            )
            .toList();
    }
}


package uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDataUtil.buildEnforcementOrderWithSelectedDefendants;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.SelectedDefendantEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.SelectedDefendantsMapper;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.List;
import java.util.UUID;

@ExtendWith(MockitoExtension.class)
class SelectedDefendantsMapperTest {

    @Mock
    private PartyRepository partyRepository;

    @InjectMocks
    private SelectedDefendantsMapper selectedDefendantsMapper;

    @Test
    void shouldMapSelectedDefendantsToEntities() {
        // Given
        UUID jessMayID = UUID.randomUUID();
        UUID jamesMayID = UUID.randomUUID();

        PartyEntity partyJessMay = PartyEntity.builder()
            .id(jessMayID)
            .firstName("Jess")
            .lastName("May")
            .build();

        PartyEntity partyJamesMay = PartyEntity.builder()
            .id(jamesMayID)
            .firstName("James")
            .lastName("May")
            .build();

        EnforcementApplicationEntity enforcementOrderEntity = new EnforcementApplicationEntity();
        List<DynamicStringListElement> selected = List.of(
                new DynamicStringListElement(jessMayID.toString(), "Jess May"),
                new DynamicStringListElement(jamesMayID.toString(), "James May")
        );

        List<DynamicStringListElement> listItems = List.of(
                new DynamicStringListElement(jessMayID.toString(), "Jess May"),
                new DynamicStringListElement(jamesMayID.toString(), "James May")
        );

        final EnforcementOrder enforcementOrder = buildEnforcementOrderWithSelectedDefendants(selected, listItems);

        when(partyRepository.findAllById(List.of(jessMayID, jamesMayID)))
            .thenReturn(List.of(partyJessMay, partyJamesMay));

        // When

        List<SelectedDefendantEntity> entities =
            selectedDefendantsMapper.mapToEntities(enforcementOrderEntity, enforcementOrder);

        // Then
        assertThat(entities).hasSize(2);

        assertThat(entities)
            .extracting(e -> e.getParty().getId())
            .containsExactlyInAnyOrder(jessMayID, jamesMayID);

        assertThat(entities)
            .allSatisfy(e -> assertThat(e.getEnfApplication())
                .isEqualTo(enforcementOrderEntity));
    }

    @Test
    void shouldReturnEmptyListWhenNoSelectedDefendants() {
        // Given
        EnforcementApplicationEntity enforcementOrderEntity = new EnforcementApplicationEntity();
        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
            .rawWarrantDetails(RawWarrantDetails.builder()
                                   .selectedDefendants(null)
                                   .build())
            .build();

        // When
        List<SelectedDefendantEntity> entities =
            selectedDefendantsMapper.mapToEntities(enforcementOrderEntity, enforcementOrder);

        // Then
        assertThat(entities).isEmpty();
    }

    @Test
    void shouldReturnEmptyListWhenNoRawWarrantDetails() {
        // Given
        EnforcementApplicationEntity enforcementOrderEntity = new EnforcementApplicationEntity();
        EnforcementOrder enforcementOrder = EnforcementOrder.builder().build();

        // When
        List<SelectedDefendantEntity> entities =
            selectedDefendantsMapper.mapToEntities(enforcementOrderEntity, enforcementOrder);

        // Then
        assertThat(entities).isEmpty();
        verifyNoInteractions(partyRepository);
    }

    @Test
    void shouldReturnEmptyListWhenSelectionHasNoValue() {
        // Given
        EnforcementApplicationEntity enforcementOrderEntity = new EnforcementApplicationEntity();
        DynamicMultiSelectStringList selectedDefendants = DynamicMultiSelectStringList.builder()
            .listItems(List.of(new DynamicStringListElement(UUID.randomUUID().toString(), "Jess May")))
            .build();
        EnforcementOrder enforcementOrder = EnforcementOrder.builder()
            .rawWarrantDetails(RawWarrantDetails.builder()
                                   .selectedDefendants(selectedDefendants)
                                   .build())
            .build();

        // When
        List<SelectedDefendantEntity> entities =
            selectedDefendantsMapper.mapToEntities(enforcementOrderEntity, enforcementOrder);

        // Then
        assertThat(entities).isEmpty();
        verifyNoInteractions(partyRepository);
    }
}

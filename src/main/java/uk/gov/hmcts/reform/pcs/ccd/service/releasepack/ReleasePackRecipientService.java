package uk.gov.hmcts.reform.pcs.ccd.service.releasepack;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlots;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackSlotFields.MAX_PACKS;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;

/**
 * Works out who can be sent the packs on the Release Pack event: every active party on the claim, as
 * "Name (Role)", all selected by default.
 */
@Service
@AllArgsConstructor
public class ReleasePackRecipientService {

    private static final Map<PartyRole, String> ROLE_LABELS = Map.of(
        PartyRole.CLAIMANT, "Claimant",
        PartyRole.DEFENDANT, "Defendant",
        PartyRole.UNDERLESSEE_OR_MORTGAGEE, "Underlessee or mortgagee",
        PartyRole.LITIGATION_FRIEND, "Litigation friend"
    );

    private static final List<PartyRole> ROLE_ORDER = List.of(
        PartyRole.CLAIMANT,
        PartyRole.DEFENDANT,
        PartyRole.UNDERLESSEE_OR_MORTGAGEE,
        PartyRole.LITIGATION_FRIEND
    );

    private final PartyService partyService;

    public List<DynamicStringListElement> recipients(ClaimEntity claim) {
        if (claim == null) {
            return List.of();
        }
        return ROLE_ORDER.stream()
            .flatMap(role -> partiesByRole(claim, role).stream()
                .map(party -> DynamicStringListElement.builder()
                    .code(party.getId().toString())
                    .label("%s (%s)".formatted(partyService.getPartyName(party), ROLE_LABELS.get(role)))
                    .build()))
            .toList();
    }

    /**
     * Fills the slots from the held packs. Each held pack has a fixed slot, its place in the list, so a pack keeps the
     * same slot however the selection changes. A selected pack gets its code and name. Its recipients are left out
     * when the slot already held that pack, so ExUI keeps the ticks already made, or set to everyone otherwise. An
     * unselected pack's slot gets an empty name, which hides it.
     */
    public ReleasePackSlots slots(List<DynamicStringListElement> heldPacks,
                                  List<DynamicStringListElement> selectedPacks,
                                  ReleasePackSlots existing,
                                  List<DynamicStringListElement> recipients) {
        Set<String> selectedCodes = selectedPacks == null ? Set.of() : selectedPacks.stream()
            .map(DynamicStringListElement::getCode)
            .collect(Collectors.toSet());

        ReleasePackSlots slots = new ReleasePackSlots();
        for (int slot = 0; slot < Math.min(heldPacks.size(), MAX_PACKS); slot++) {
            DynamicStringListElement pack = heldPacks.get(slot);
            if (!selectedCodes.contains(pack.getCode())) {
                slots.setSlot(slot, "", "", null);
            } else if (alreadyInSlot(existing, slot, pack)) {
                slots.setSlot(slot, pack.getCode(), pack.getLabel(), null);
            } else {
                slots.setSlot(slot, pack.getCode(), pack.getLabel(), allSelected(recipients));
            }
        }
        return slots;
    }

    /** Whether every selected pack fits in a slot. */
    public boolean fitsInSlots(List<DynamicStringListElement> heldPacks, List<DynamicStringListElement> selectedPacks) {
        if (selectedPacks == null) {
            return true;
        }
        List<String> heldCodes = heldPacks.stream().map(DynamicStringListElement::getCode).toList();
        return selectedPacks.stream().allMatch(pack -> heldCodes.indexOf(pack.getCode()) < MAX_PACKS);
    }

    private static boolean alreadyInSlot(ReleasePackSlots existing, int slot, DynamicStringListElement pack) {
        return existing != null
            && StringUtils.isNotEmpty(existing.packName(slot))
            && pack.getCode().equals(existing.packCode(slot));
    }

    private static DynamicMultiSelectStringList allSelected(List<DynamicStringListElement> recipients) {
        return DynamicMultiSelectStringList.builder()
            .value(new ArrayList<>(recipients))
            .listItems(recipients)
            .build();
    }
}

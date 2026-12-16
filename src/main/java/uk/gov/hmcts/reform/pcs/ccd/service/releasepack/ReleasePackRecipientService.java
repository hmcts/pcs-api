package uk.gov.hmcts.reform.pcs.ccd.service.releasepack;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.releasepack.ReleasePackRecipients;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicMultiSelectStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;

/**
 * Builds the recipient sections of the Release Pack event: one per selected pack, listing every active party
 * on the claim as "Name (Role)", all selected by default.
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
     * One section per selected pack, in the order the packs are selected. A pack that already had a section keeps
     * its recipients, so coming back to change the packs does not undo choices already made; a new pack starts with
     * every recipient selected.
     */
    public List<ListValue<ReleasePackRecipients>> sections(List<DynamicStringListElement> selectedPacks,
                                                           List<ListValue<ReleasePackRecipients>> existing,
                                                           List<DynamicStringListElement> recipients) {
        Map<String, ReleasePackRecipients> existingByPack = Stream.ofNullable(existing)
            .flatMap(List::stream)
            .map(ListValue::getValue)
            .filter(Objects::nonNull)
            .filter(section -> section.getPackCode() != null)
            .collect(Collectors.toMap(
                ReleasePackRecipients::getPackCode, Function.identity(), (first, second) -> first));

        return Stream.ofNullable(selectedPacks)
            .flatMap(List::stream)
            .map(pack -> ListValue.<ReleasePackRecipients>builder()
                .value(existingByPack.containsKey(pack.getCode())
                           ? existingByPack.get(pack.getCode())
                           : newSection(pack, recipients))
                .build())
            .toList();
    }

    private static ReleasePackRecipients newSection(DynamicStringListElement pack,
                                                    List<DynamicStringListElement> recipients) {
        return ReleasePackRecipients.builder()
            .packCode(pack.getCode())
            .packName(pack.getLabel())
            .recipients(DynamicMultiSelectStringList.builder()
                            .value(new ArrayList<>(recipients))
                            .listItems(recipients)
                            .build())
            .build();
    }
}

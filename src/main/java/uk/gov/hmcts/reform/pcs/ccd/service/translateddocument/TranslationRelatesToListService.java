package uk.gov.hmcts.reform.pcs.ccd.service.translateddocument;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.translateddocument.TranslationRelatesToKind;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;

import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import static uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState.COUNTER_CLAIM_ISSUED;
import static uk.gov.hmcts.reform.pcs.config.ClockConfiguration.UK_ZONE_ID;

/**
 * Builds the "What does the translation relate to?" options: main claim first, "Other" last, the rest oldest first.
 */
@Service
@RequiredArgsConstructor
public class TranslationRelatesToListService {

    public static final String MAIN_CLAIM_CODE = "MAIN_CLAIM";
    public static final String GEN_APP_PREFIX = "GEN_APP";
    public static final String COUNTERCLAIM_PREFIX = "COUNTERCLAIM";
    public static final String RESPONSE_PREFIX = "RESPONSE";
    public static final String OTHER_CODE = "OTHER";

    static final String MAIN_CLAIM_LABEL = "Main claim";
    static final String OTHER_LABEL = "Other";

    private static final DateTimeFormatter DATE_FORMATTER = DateTimeFormatter.ofPattern("d MMMM yyyy");

    private final PartyService partyService;

    /**
     * Which kind of option a code from {@link #buildRelatesToList} is, or null if it isn't one.
     */
    public static TranslationRelatesToKind kindOf(String code) {
        if (code == null) {
            return null;
        }
        if (MAIN_CLAIM_CODE.equals(code)) {
            return TranslationRelatesToKind.MAIN_CLAIM;
        }
        if (OTHER_CODE.equals(code)) {
            return TranslationRelatesToKind.OTHER;
        }
        if (code.startsWith(GEN_APP_PREFIX + ":")) {
            return TranslationRelatesToKind.GEN_APP;
        }
        if (code.startsWith(COUNTERCLAIM_PREFIX + ":")) {
            return TranslationRelatesToKind.COUNTERCLAIM;
        }
        if (code.startsWith(RESPONSE_PREFIX + ":")) {
            return TranslationRelatesToKind.RESPONSE;
        }
        return null;
    }

    public DynamicStringList buildRelatesToList(PcsCaseEntity pcsCaseEntity) {
        ClaimEntity mainClaim = pcsCaseEntity.getMainClaim();

        List<Option> submissions = new ArrayList<>();
        submissions.addAll(genAppOptions(pcsCaseEntity.getGenApps(), mainClaim));
        submissions.addAll(counterClaimOptions(pcsCaseEntity.getCounterClaims(), mainClaim));
        submissions.addAll(responseOptions(pcsCaseEntity.getDefendantResponses(), mainClaim));
        submissions.sort(Comparator.comparing(Option::date));

        List<DynamicStringListElement> listItems = new ArrayList<>();
        listItems.add(element(MAIN_CLAIM_CODE, label(MAIN_CLAIM_LABEL, mainClaimDate(mainClaim))));
        submissions.forEach(option -> listItems.add(element(option.code(), option.label())));
        listItems.add(element(OTHER_CODE, OTHER_LABEL));

        return DynamicStringList.builder()
            .listItems(listItems)
            .build();
    }

    private List<Option> genAppOptions(Collection<GenAppEntity> genApps, ClaimEntity mainClaim) {
        if (genApps == null) {
            return List.of();
        }
        return genApps.stream()
            .filter(Objects::nonNull)
            .filter(genApp -> genApp.getState() == GenAppState.GEN_APP_ISSUED)
            .filter(genApp -> genApp.getApplicationSubmittedDate() != null)
            .map(genApp -> new Option(
                GEN_APP_PREFIX + ":" + genApp.getId(),
                label(withParty("General Application GA%d".formatted(genApp.getRank()), mainClaim, genApp.getParty()),
                      genApp.getApplicationSubmittedDate()),
                genApp.getApplicationSubmittedDate()
            ))
            .toList();
    }

    private List<Option> counterClaimOptions(List<CounterClaimEntity> counterClaims, ClaimEntity mainClaim) {
        if (counterClaims == null) {
            return List.of();
        }
        return counterClaims.stream()
            .filter(Objects::nonNull)
            .filter(counterClaim -> counterClaim.getStatus() == COUNTER_CLAIM_ISSUED)
            .map(counterClaim -> {
                LocalDateTime date = firstNonNull(counterClaim.getClaimIssuedDate(),
                                                  counterClaim.getClaimSubmittedDate());
                String name = withParty(counterClaim.getRank() != null
                    ? "Counterclaim CC%d".formatted(counterClaim.getRank())
                    : "Counterclaim", mainClaim, counterClaim.getParty());
                return new Option(COUNTERCLAIM_PREFIX + ":" + counterClaim.getId(), label(name, date), date);
            })
            .filter(option -> option.date() != null)
            .toList();
    }

    private List<Option> responseOptions(List<DefendantResponseEntity> responses, ClaimEntity mainClaim) {
        if (responses == null) {
            return List.of();
        }
        return responses.stream()
            .filter(Objects::nonNull)
            .filter(response -> response.getResponseSubmittedDate() != null)
            .map(response -> new Option(
                RESPONSE_PREFIX + ":" + response.getId(),
                label(withParty("Defence", mainClaim, response.getParty()), response.getResponseSubmittedDate()),
                response.getResponseSubmittedDate()
            ))
            .toList();
    }

    // Case File View names a party's document "<name> - Claimant 1" or "<name> - Defendant 1".
    private String withParty(String name, ClaimEntity mainClaim, PartyEntity party) {
        if (mainClaim == null || party == null) {
            return name;
        }
        String partyLabel = partyService.getPartyLabel(mainClaim, party.getId());
        return partyLabel == null ? name : name + " - " + partyLabel;
    }

    private static LocalDateTime mainClaimDate(ClaimEntity mainClaim) {
        if (mainClaim == null) {
            return null;
        }
        return firstNonNull(mainClaim.getClaimIssuedDate(), mainClaim.getClaimSubmittedDate());
    }

    // Dates are stored in UTC; show them in UK time, as the rest of the case does.
    private static String label(String name, LocalDateTime date) {
        if (date == null) {
            return name;
        }
        return "%s - submitted %s".formatted(
            name, DATE_FORMATTER.format(date.atZone(ZoneOffset.UTC).withZoneSameInstant(UK_ZONE_ID)));
    }

    private static DynamicStringListElement element(String code, String label) {
        return DynamicStringListElement.builder()
            .code(code)
            .label(label)
            .build();
    }

    private static LocalDateTime firstNonNull(LocalDateTime first, LocalDateTime second) {
        return first != null ? first : second;
    }

    private record Option(String code, String label, LocalDateTime date) {
    }
}

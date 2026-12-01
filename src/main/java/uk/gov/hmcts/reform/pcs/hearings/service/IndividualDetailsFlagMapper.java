package uk.gov.hmcts.reform.pcs.hearings.service;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.hearings.model.IndividualDetails;

/**
 * Fills the hearing fields that come from one person's flags.
 */
@Component
public class IndividualDetailsFlagMapper {

    static final String ACTIVE = "Active";
    static final String VULNERABLE_USER = "PF0002";
    static final String SPOKEN_LANGUAGE_INTERPRETER = "PF0015";
    static final String SIGN_LANGUAGE_INTERPRETER = "RA0042";
    static final int MAX_OTHER_DETAILS_LENGTH = 3000;
    static final String TRUNCATION_MARKER = "...";

    private static final Set<FlagGroup> ADJUSTMENT_GROUPS =
        EnumSet.of(FlagGroup.REASONABLE_ADJUSTMENTS, FlagGroup.SPECIAL_MEASURES);

    private static final Comparator<CasePartyFlagEntity> BY_FLAG_CODE =
        Comparator.comparing(IndividualDetailsFlagMapper::code);

    /**
     * Flag categories in the order they appear in otherReasonableAdjustmentDetails.
     */
    enum FlagGroup {
        REASONABLE_ADJUSTMENTS("RA", "Reasonable Adjustments"),
        SPECIAL_MEASURES("SM", "Special Measures"),
        PARTY_FLAGS("PF", "Party Flags");

        private final String codePrefix;
        private final String heading;

        FlagGroup(String codePrefix, String heading) {
            this.codePrefix = codePrefix;
            this.heading = heading;
        }

        static Optional<FlagGroup> of(CasePartyFlagEntity flag) {
            if (flag.getFlagRefData() == null || flag.getFlagRefData().getFlagCode() == null) {
                return Optional.empty();
            }
            return Arrays.stream(values())
                .filter(group -> code(flag).startsWith(group.codePrefix))
                .findFirst();
        }
    }

    public IndividualDetails map(List<CasePartyFlagEntity> flags) {
        List<CasePartyFlagEntity> activeFlags = activeFlags(flags);
        IndividualDetails details = new IndividualDetails();

        Optional<CasePartyFlagEntity> vulnerableUser = activeFlags.stream()
            .filter(flag -> hasCode(flag, VULNERABLE_USER))
            .findFirst();
        details.setVulnerableFlag(vulnerableUser.isPresent());
        vulnerableUser
            .map(CasePartyFlagEntity::getFlagComment)
            .filter(IndividualDetailsFlagMapper::hasText)
            .ifPresent(details::setVulnerabilityDetails);

        Optional<CasePartyFlagEntity> languageSource = interpreterLanguageFlag(activeFlags);
        details.setInterpreterLanguage(languageSource.map(CasePartyFlagEntity::getSubTypeKey).orElse(null));

        List<String> adjustmentCodes = reasonableAdjustmentCodes(activeFlags);
        details.setReasonableAdjustments(adjustmentCodes.isEmpty() ? null : adjustmentCodes);
        details.setOtherReasonableAdjustmentDetails(otherReasonableAdjustmentDetails(activeFlags, languageSource));
        return details;
    }

    private List<CasePartyFlagEntity> activeFlags(List<CasePartyFlagEntity> flags) {
        if (flags == null) {
            return List.of();
        }
        return flags.stream()
            .filter(flag -> flag.getFlagRefData() != null && flag.getFlagRefData().getFlagCode() != null)
            .filter(flag -> ACTIVE.equals(flag.getDefaultStatus()))
            .toList();
    }

    private Optional<CasePartyFlagEntity> interpreterLanguageFlag(List<CasePartyFlagEntity> activeFlags) {
        return listedLanguageFlag(activeFlags, SPOKEN_LANGUAGE_INTERPRETER)
            .or(() -> listedLanguageFlag(activeFlags, SIGN_LANGUAGE_INTERPRETER));
    }

    private Optional<CasePartyFlagEntity> listedLanguageFlag(List<CasePartyFlagEntity> activeFlags, String flagCode) {
        return activeFlags.stream()
            .filter(flag -> hasCode(flag, flagCode))
            .filter(IndividualDetailsFlagMapper::isLanguageFromList)
            .filter(flag -> !hasText(flag.getFlagComment()))
            .findFirst();
    }

    private List<String> reasonableAdjustmentCodes(List<CasePartyFlagEntity> activeFlags) {
        return activeFlags.stream()
            .filter(flag -> FlagGroup.of(flag).filter(ADJUSTMENT_GROUPS::contains).isPresent())
            .filter(flag -> !isInterpreter(flag))
            .filter(flag -> Boolean.TRUE.equals(flag.getFlagRefData().getHearingRelevant()))
            .filter(flag -> !hasText(flag.getFlagComment()))
            .sorted(BY_FLAG_CODE)
            .map(IndividualDetailsFlagMapper::code)
            .toList();
    }

    private String otherReasonableAdjustmentDetails(List<CasePartyFlagEntity> activeFlags,
                                                    Optional<CasePartyFlagEntity> languageSource) {
        String details = Arrays.stream(FlagGroup.values())
            .map(group -> groupLine(group, activeFlags, languageSource.orElse(null)))
            .flatMap(Optional::stream)
            .collect(Collectors.joining("\n"));
        if (details.isEmpty()) {
            return null;
        }
        if (details.length() <= MAX_OTHER_DETAILS_LENGTH) {
            return details;
        }
        return details.substring(0, MAX_OTHER_DETAILS_LENGTH - TRUNCATION_MARKER.length()) + TRUNCATION_MARKER;
    }

    private Optional<String> groupLine(FlagGroup group,
                                       List<CasePartyFlagEntity> activeFlags,
                                       CasePartyFlagEntity languageSource) {
        List<String> entries = activeFlags.stream()
            .filter(flag -> FlagGroup.of(flag).filter(group::equals).isPresent())
            .filter(flag -> belongsInOtherDetails(group, flag, languageSource))
            .filter(flag -> hasText(flag.getFlagRefData().getFlagName()))
            .sorted(BY_FLAG_CODE)
            .map(this::entry)
            .toList();
        if (entries.isEmpty()) {
            return Optional.empty();
        }
        return Optional.of(group.heading + ": " + String.join(", ", entries) + ".");
    }

    private boolean belongsInOtherDetails(FlagGroup group,
                                          CasePartyFlagEntity flag,
                                          CasePartyFlagEntity languageSource) {
        return switch (group) {
            case REASONABLE_ADJUSTMENTS -> hasCode(flag, SIGN_LANGUAGE_INTERPRETER)
                ? belongsAsInterpreterInOtherDetails(flag, languageSource)
                : hasText(flag.getFlagComment());
            case SPECIAL_MEASURES -> hasText(flag.getFlagComment());
            case PARTY_FLAGS -> isInterpreter(flag)
                ? belongsAsInterpreterInOtherDetails(flag, languageSource)
                : !hasCode(flag, VULNERABLE_USER);
        };
    }

    /**
     * Interpreters go in other details when typed in, commented, or left unused because another
     * interpreter flag was chosen for interpreterLanguage.
     */
    private boolean belongsAsInterpreterInOtherDetails(CasePartyFlagEntity flag,
                                                       CasePartyFlagEntity languageSource) {
        if (!isLanguageFromList(flag) || hasText(flag.getFlagComment())) {
            return true;
        }
        return languageSource != null && flag != languageSource;
    }

    private String entry(CasePartyFlagEntity flag) {
        List<String> extras = new ArrayList<>();
        if (isInterpreter(flag) && hasText(flag.getSubTypeValue())) {
            String label = isLanguageFromList(flag) ? "Language selected: " : "Language entered: ";
            extras.add(label + flag.getSubTypeValue());
        }
        if (hasText(flag.getFlagComment())) {
            extras.add("Comment: " + flag.getFlagComment());
        }
        String name = flag.getFlagRefData().getFlagName();
        return extras.isEmpty() ? name : name + " (" + String.join(", ", extras) + ")";
    }

    // Only called for flags kept by activeFlags, which drops null flag_ref_data / flag_code
    private static String code(CasePartyFlagEntity flag) {
        return flag.getFlagRefData().getFlagCode();
    }

    private static boolean isInterpreter(CasePartyFlagEntity flag) {
        return hasCode(flag, SPOKEN_LANGUAGE_INTERPRETER) || hasCode(flag, SIGN_LANGUAGE_INTERPRETER);
    }

    // A language picked from the reference data list has a key; a manually entered one does not
    private static boolean isLanguageFromList(CasePartyFlagEntity flag) {
        return hasText(flag.getSubTypeKey());
    }

    private static boolean hasCode(CasePartyFlagEntity flag, String flagCode) {
        return flagCode.equals(code(flag));
    }

    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}

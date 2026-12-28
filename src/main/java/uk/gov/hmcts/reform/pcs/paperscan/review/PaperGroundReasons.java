package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * Puts the reasons written in N119 4.1 on the grounds the caseworker chose, as the online claim keeps a reason for each
 * ground. A reason goes to the chosen ground that has the number it is written for. When none of them does, all the
 * reasons go to the first ground chosen, and whatever is left, which is for a ground that was not chosen or for none,
 * is kept in a case note.
 */
public final class PaperGroundReasons {

    static final int MAX_REASON = 500;

    private static final Pattern GROUND_NUMBER = Pattern.compile(
        "(?i)\\((?:ground|section)\\s+(\\d+[a-z]*)\\)\\s*$");
    private static final String NOT_FOR_A_GROUND = "N119 4.1, reason not for a ground: ";
    private static final String GROUND_NOT_CHOSEN = "N119 4.1, reason for ground %s, which was not chosen: ";
    private static final String NOT_ATTACHED_TO_A_GROUND = "N119 4.1, reason for the grounds: ";

    /**
     * The reason for each ground by its value, and the lines of what is left over.
     */
    public record Resolution(Map<String, String> byGround, List<String> leftover) {
    }

    private PaperGroundReasons() {
    }

    /**
     * The reasons of the answers on the grounds they chose, for the claim's country, tenancy and claimant.
     */
    public static Resolution resolve(PaperClaimReviewRequest answers) {
        PaperClaimReviewRequest.Tenancy tenancy = answers.tenancy();
        Optional<PaperGrounds.Family> family = tenancy == null ? Optional.empty()
            : PaperGrounds.family(answers.legislativeCountry(), tenancy.type(), tenancy.walesType(),
                                  answers.claimantType());
        List<GroundReason> reasons = answers.particulars() == null ? null : answers.particulars().groundReasons();
        return resolve(family.orElse(null), answers.grounds(), reasons);
    }

    static Resolution resolve(PaperGrounds.Family family, Collection<String> chosenValues,
                              List<GroundReason> reasons) {
        Map<String, String> byGround = new LinkedHashMap<>();
        List<String> leftover = new ArrayList<>();
        List<GroundReason> written = reasons == null ? List.of() : reasons.stream()
            .filter(reason -> reason != null && StringUtils.isNotBlank(reason.reason())).toList();
        if (written.isEmpty() || family == null || chosenValues == null) {
            return new Resolution(byGround, leftover);
        }
        List<PaperGrounds.Ground> chosen = PaperGrounds.chosen(family, chosenValues).stream().toList();
        List<GroundReason> unmatched = new ArrayList<>(written);
        for (PaperGrounds.Ground ground : chosen) {
            Optional<String> number = number(ground);
            List<GroundReason> forGround = number.isEmpty() ? List.of() : written.stream()
                .filter(reason -> number.get().equalsIgnoreCase(StringUtils.trimToEmpty(reason.ground())))
                .toList();
            if (!forGround.isEmpty()) {
                byGround.put(ground.value(), join(forGround));
                unmatched.removeAll(forGround);
            }
        }
        if (byGround.isEmpty()) {
            chosenValues.stream().filter(value -> chosen.stream().anyMatch(ground -> ground.value().equals(value)))
                .findFirst().ifPresent(first -> byGround.put(first, join(written)));
            unmatched.clear();
        }
        for (GroundReason reason : unmatched) {
            String number = StringUtils.trimToNull(reason.ground());
            leftover.add((number == null ? NOT_FOR_A_GROUND : GROUND_NOT_CHOSEN.formatted(number))
                             + reason.reason().strip());
        }
        if (byGround.isEmpty() && !written.isEmpty() && chosen.isEmpty()) {
            leftover.add(NOT_ATTACHED_TO_A_GROUND + join(written));
        }
        return new Resolution(byGround, leftover);
    }

    /**
     * The number the form gives a ground, taken from the label the online claim gives it, for example 8 or 14A.
     */
    static Optional<String> number(PaperGrounds.Ground ground) {
        Matcher matcher = GROUND_NUMBER.matcher(ground.label());
        return matcher.find() ? Optional.of(matcher.group(1).toUpperCase(Locale.UK)) : Optional.empty();
    }

    private static String join(List<GroundReason> reasons) {
        return reasons.stream().map(reason -> reason.reason().strip()).collect(Collectors.joining("\n\n"));
    }
}

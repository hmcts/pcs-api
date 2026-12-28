package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.apache.commons.lang3.StringUtils;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5Ground;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * The reasons written in N119 4.1, which the online claim keeps for each chosen ground. The review keys each reason by
 * the value of the ground it is for. The number a reason is written for is matched to the chosen grounds once, when
 * the review is pre-filled, and a reason that is for none of them is kept apart from the grounds. A case is saved
 * with each reason on the chosen ground it is keyed by and the rest in a case note.
 */
public final class PaperGroundReasons {

    static final int MAX_REASON = 500;

    private static final Pattern GROUND_NUMBER = Pattern.compile(
        "(?i)\\((?:ground|section)\\s+(\\d+[a-z]*|[a-i])\\)\\s*$");
    private static final String NOT_FOR_A_GROUND = "N119 4.1, reason not for a ground: ";
    private static final String GROUND_NOT_CHOSEN = "N119 4.1, reason for ground %s, which was not chosen: ";

    /**
     * The reason for each chosen ground by its value, and the lines of what is kept in the case note.
     */
    public record Resolution(Map<String, String> byGround, List<String> leftover) {
    }

    private PaperGroundReasons() {
    }

    /**
     * Line breaks as one character, which is how the online claim counts them.
     */
    static String normalised(String text) {
        return text == null ? null : text.replace("\r\n", "\n");
    }

    static int length(String text) {
        return text == null ? 0 : normalised(text).length();
    }

    /**
     * The grounds the answers' country, tenancy and claimant offer. It is empty until all three are known, as the
     * grounds an assured tenancy offers depend on the claimant.
     */
    static Optional<PaperGrounds.Family> family(PaperClaimReviewRequest answers) {
        PaperClaimReviewRequest.Tenancy tenancy = answers.tenancy();
        return tenancy == null || StringUtils.isBlank(answers.claimantType()) ? Optional.empty()
            : PaperGrounds.family(answers.legislativeCountry(), tenancy.type(), tenancy.walesType(),
                                  answers.claimantType());
    }

    /**
     * Where the reasons of the answers go when the case is saved: each on the chosen ground it is keyed by. A reason
     * for a ground that was not chosen, and each of the reasons kept apart, are left for the case note.
     */
    public static Resolution resolve(PaperClaimReviewRequest answers) {
        PaperClaimReviewRequest.Particulars particulars = answers.particulars();
        return resolve(family(answers).orElse(null), answers.grounds(),
                       particulars == null ? null : particulars.groundReasons(),
                       particulars == null ? null : particulars.unassignedReasons());
    }

    static Resolution resolve(PaperGrounds.Family family, Collection<String> chosenValues,
                              List<GroundReason> reasons, List<String> unassigned) {
        Map<String, List<String>> byGround = new LinkedHashMap<>();
        List<String> leftover = new ArrayList<>();
        List<String> chosen = family == null || chosenValues == null ? List.of()
            : PaperGrounds.chosen(family, chosenValues).stream().map(PaperGrounds.Ground::value).toList();
        if (unassigned != null) {
            unassigned.stream().filter(StringUtils::isNotBlank)
                .forEach(text -> leftover.add(NOT_FOR_A_GROUND + normalised(text.strip())));
        }
        for (GroundReason reason : written(reasons)) {
            String ground = StringUtils.trimToEmpty(reason.ground());
            if (chosen.contains(ground)) {
                byGround.computeIfAbsent(ground, key -> new ArrayList<>()).add(reason.reason().strip());
            } else {
                leftover.add(GROUND_NOT_CHOSEN.formatted(labelOf(family, ground))
                                 + normalised(reason.reason().strip()));
            }
        }
        Map<String, String> joined = new LinkedHashMap<>();
        byGround.forEach((ground, texts) -> joined.put(ground, normalised(String.join("\n\n", texts))));
        return new Resolution(joined, leftover);
    }

    /**
     * The label of a ground by its value, or the value when the family does not offer it.
     */
    static String labelOf(PaperGrounds.Family family, String value) {
        if (family == null) {
            return value;
        }
        return PaperGrounds.grounds(family).stream().filter(offered -> offered.value().equals(value)).findFirst()
            .map(PaperGrounds.Ground::label).orElse(value);
    }

    static List<GroundReason> written(List<GroundReason> reasons) {
        return reasons == null ? List.of() : reasons.stream()
            .filter(reason -> reason != null && StringUtils.isNotBlank(reason.reason())).toList();
    }

    /**
     * The answers with the reasons keyed by ground. Reasons read from a scan, or saved before they were keyed by
     * ground, are written for the number the form gives a ground. They are given to the chosen grounds with that
     * number, or all to the first chosen ground when none of them has one, and what is left is returned as reasons
     * that are for no chosen ground. Reasons that are keyed by ground already are returned as they are, and so are
     * all of them while the grounds that apply are not known, which is until the country, tenancy and claimant are.
     */
    public static PaperClaimReviewRequest keyed(PaperClaimReviewRequest answers) {
        return keyed(answers, Set.of(), List.of());
    }

    /**
     * As {@link #keyed(PaperClaimReviewRequest)}, for answers that have no grounds chosen yet: the grounds chosen
     * are the ones the ticks and the named grounds pre-select.
     */
    public static PaperClaimReviewRequest keyed(PaperClaimReviewRequest answers, Set<N5Ground> ticked,
                                                List<String> named) {
        PaperClaimReviewRequest.Particulars particulars = answers.particulars();
        PaperGrounds.Family family = family(answers).orElse(null);
        if (particulars == null || family == null || written(particulars.groundReasons()).isEmpty()
            || !writtenForNumbers(family, particulars.groundReasons())) {
            return answers;
        }
        Collection<String> values = answers.grounds() != null ? answers.grounds()
            : PaperGrounds.preselected(family, ticked, named);
        List<PaperGrounds.Ground> chosen = values.stream().distinct()
            .flatMap(value -> PaperGrounds.chosen(family, List.of(value)).stream()).toList();
        List<GroundReason> written = written(particulars.groundReasons());
        List<GroundReason> keyed = new ArrayList<>();
        List<GroundReason> unmatched = new ArrayList<>(written);
        Map<GroundReason, Integer> position = new LinkedHashMap<>();
        for (PaperGrounds.Ground ground : chosen) {
            Optional<String> number = number(ground);
            List<GroundReason> forGround = number.isEmpty() ? List.of() : written.stream()
                .filter(reason -> number.get().equalsIgnoreCase(StringUtils.trimToEmpty(reason.ground())))
                .toList();
            if (!forGround.isEmpty()) {
                GroundReason forThisGround = new GroundReason(ground.value(), join(forGround));
                keyed.add(forThisGround);
                position.put(forThisGround, written.indexOf(forGround.getFirst()));
                unmatched.removeAll(forGround);
            }
        }
        keyed.sort(Comparator.comparing(position::get));
        List<String> unassigned = new ArrayList<>(existing(particulars.unassignedReasons()));
        if (keyed.isEmpty() && !chosen.isEmpty()) {
            keyed.add(new GroundReason(chosen.getFirst().value(), join(written)));
            unmatched.clear();
        }
        for (GroundReason reason : unmatched) {
            String number = StringUtils.trimToNull(reason.ground());
            unassigned.add((number == null ? "" : "Ground %s: ".formatted(number)) + reason.reason().strip());
        }
        return answers.withParticulars(particulars.withGroundReasons(keyed).withUnassignedReasons(unassigned));
    }

    private static List<String> existing(List<String> unassigned) {
        return unassigned == null ? List.of() : unassigned.stream().filter(StringUtils::isNotBlank).toList();
    }

    /**
     * Whether any reason is written for a number, or for no ground at all, and not keyed by the value of a ground.
     */
    private static boolean writtenForNumbers(PaperGrounds.Family family, List<GroundReason> reasons) {
        return written(reasons).stream().anyMatch(reason -> {
            String ground = StringUtils.trimToNull(reason.ground());
            return ground == null
                || PaperGrounds.grounds(family).stream().noneMatch(offered -> offered.value().equals(ground));
        });
    }

    /**
     * The number the form gives a ground, taken from the label the online claim gives it, for example 8, 14A or
     * the letter of a Welsh estate management ground.
     */
    static Optional<String> number(PaperGrounds.Ground ground) {
        Matcher matcher = GROUND_NUMBER.matcher(ground.label());
        return matcher.find() ? Optional.of(matcher.group(1).toUpperCase(Locale.UK)) : Optional.empty();
    }

    private static String join(List<GroundReason> reasons) {
        return reasons.stream().map(reason -> reason.reason().strip()).collect(Collectors.joining("\n\n"));
    }
}

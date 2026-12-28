package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;
import org.apache.commons.lang3.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * What the N5 and the N119 say about the claim in the alternative to possession, which they ask in several places: a
 * demotion of the tenancy, an order suspending the right to buy, the section of the Housing Act each is made under
 * and what kind of claimant is making it. The text is one "Label: value" line for each part that was read.
 */
public record AlternativesReading(Boolean demotion, Boolean suspension, String demotionAct, String suspensionAct,
                                  ClaimantKind claimantKind) {

    private static final String DEMOTION = "Demotion of tenancy: ";
    private static final String SUSPENSION = "Suspension of the right to buy: ";
    private static final String DEMOTION_ACT = "Demotion section: ";
    private static final String SUSPENSION_ACT = "Suspension section: ";
    private static final String CLAIMANT = "Claimant: ";
    private static final String YES = "Yes";
    private static final String NO = "No";

    /**
     * The kinds of claimant question 12 lists, with the type of claimant the online claim records for each.
     */
    @Getter
    public enum ClaimantKind {
        LOCAL_AUTHORITY("Local authority", "PROVIDER_OF_SOCIAL_HOUSING", "local authority"),
        HOUSING_ACTION_TRUST("Housing action trust", null, "housing action trust"),
        REGISTERED_PROVIDER("Registered provider of social housing", "PROVIDER_OF_SOCIAL_HOUSING",
            "registered social landlord or a private registered provider of social housing"),
        OTHER("Other", "OTHER", "other please specify suspension claims only", "other please specify");

        private final String displayName;
        private final String claimantType;
        private final List<String> labels;

        ClaimantKind(String displayName, String claimantType, String... labels) {
            this.displayName = displayName;
            this.claimantType = claimantType;
            this.labels = List.of(labels);
        }

        public static Optional<ClaimantKind> fromDisplayName(String displayName) {
            return Arrays.stream(values()).filter(kind -> kind.displayName.equals(displayName)).findFirst();
        }
    }

    public String text() {
        List<String> lines = new ArrayList<>();
        add(lines, DEMOTION, demotion == null ? null : demotion ? YES : NO);
        add(lines, SUSPENSION, suspension == null ? null : suspension ? YES : NO);
        add(lines, DEMOTION_ACT, demotionAct);
        add(lines, SUSPENSION_ACT, suspensionAct);
        add(lines, CLAIMANT, claimantKind == null ? null : claimantKind.getDisplayName());
        return String.join("\n", lines);
    }

    public static Optional<AlternativesReading> read(String text) {
        if (StringUtils.isBlank(text)) {
            return Optional.empty();
        }
        return Optional.of(new AlternativesReading(
            yesNo(line(text, DEMOTION)), yesNo(line(text, SUSPENSION)), line(text, DEMOTION_ACT),
            line(text, SUSPENSION_ACT), ClaimantKind.fromDisplayName(line(text, CLAIMANT)).orElse(null)));
    }

    private static Boolean yesNo(String value) {
        return value == null ? null : YES.equals(value);
    }

    private static void add(List<String> lines, String label, String value) {
        if (StringUtils.isNotBlank(value)) {
            lines.add(label + value.strip());
        }
    }

    private static String line(String text, String label) {
        return text.lines()
            .filter(line -> line.startsWith(label))
            .map(line -> StringUtils.trimToNull(line.substring(label.length())))
            .findFirst()
            .orElse(null);
    }
}

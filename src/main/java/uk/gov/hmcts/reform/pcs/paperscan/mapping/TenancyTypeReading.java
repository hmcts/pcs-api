package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;

import java.util.EnumSet;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Matches the type of tenancy as it is written on the N119 to the online claim's types of tenancy in England. The
 * text is free: an assured shorthold tenancy is an assured tenancy to the online claim. Text that names none of
 * the types, or names more than one, is not matched.
 */
public final class TenancyTypeReading {

    private static final Pattern ASSURED = Pattern.compile("\\b(assured|shorthold|ast)\\b");
    private static final Pattern SECURE = Pattern.compile("\\bsecure\\b");
    private static final Pattern INTRODUCTORY = Pattern.compile("\\bintroductory\\b");
    private static final Pattern FLEXIBLE = Pattern.compile("\\bflexible\\b");
    private static final Pattern DEMOTED = Pattern.compile("\\bdemoted\\b");
    private static final Pattern NOT_AN_ONLINE_TYPE = Pattern.compile(
        "\\b(regulated|excluded|licen[cs]e|mortgage|none|n/?a)\\b");

    private TenancyTypeReading() {
    }

    public static Optional<TenancyLicenceType> match(String written) {
        if (written == null || written.isBlank()) {
            return Optional.empty();
        }
        String text = written.toLowerCase(Locale.UK).replace("’", "'");
        if (NOT_AN_ONLINE_TYPE.matcher(text).find()) {
            return Optional.empty();
        }
        Set<TenancyLicenceType> found = EnumSet.noneOf(TenancyLicenceType.class);
        add(found, ASSURED, text, TenancyLicenceType.ASSURED_TENANCY);
        add(found, SECURE, text, TenancyLicenceType.SECURE_TENANCY);
        add(found, INTRODUCTORY, text, TenancyLicenceType.INTRODUCTORY_TENANCY);
        add(found, FLEXIBLE, text, TenancyLicenceType.FLEXIBLE_TENANCY);
        add(found, DEMOTED, text, TenancyLicenceType.DEMOTED_TENANCY);
        return found.size() == 1 ? Optional.of(found.iterator().next()) : Optional.empty();
    }

    private static void add(Set<TenancyLicenceType> found, Pattern pattern, String text, TenancyLicenceType type) {
        if (pattern.matcher(text).find()) {
            found.add(type);
        }
    }
}

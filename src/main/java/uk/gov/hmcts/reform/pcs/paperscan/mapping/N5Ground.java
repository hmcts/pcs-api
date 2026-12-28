package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import lombok.Getter;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * The grounds the N5 claim form offers to tick: the other claims of section 3.1 and the claims of section 3.2.
 */
@Getter
public enum N5Ground {
    RENT_ARREARS("Rent arrears", "rent arrears (online issue available)", "rent arrears"),
    OTHER_BREACH_OF_TENANCY("Other breach of tenancy", "other breach of tenancy"),
    FORFEITURE_OF_LEASE("Forfeiture of the lease", "forfeiture of the lease", "forfeiture"),
    MORTGAGE_ARREARS("Mortgage arrears", "mortgage arrears (online issue available)", "mortgage arrears"),
    OTHER_BREACH_OF_MORTGAGE("Other breach of the mortgage", "other breach of the mortgage"),
    TRESPASS("Trespass", "trespass"),
    LANDLORD_OR_FAMILY_TO_MOVE_IN("Landlord or a family member wants to move in",
        "the landlord or one of their family members want to move in"),
    LANDLORD_TO_SELL("Landlord wants to sell the property", "the landlord wants to sell the property"),
    FORMER_TENANT_DIED("Former tenant died and the tenancy was passed on",
        "the former tenant died and the tenancy was passed on through will or intestacy"),
    OTHER("Other", "other (please specify)"),
    ANTISOCIAL_BEHAVIOUR("Actual or threatened anti-social behaviour",
        "actual or threatened anti-social behaviour"),
    UNLAWFUL_PURPOSES("Actual or threatened use of the property for unlawful purposes",
        "actual or threatened use of the property for unlawful purposes");

    private final String displayName;
    private final List<String> labels;

    N5Ground(String displayName, String... labels) {
        this.displayName = displayName;
        this.labels = List.of(labels);
    }

    public static Optional<N5Ground> fromDisplayName(String displayName) {
        return Arrays.stream(values()).filter(ground -> ground.displayName.equals(displayName)).findFirst();
    }
}

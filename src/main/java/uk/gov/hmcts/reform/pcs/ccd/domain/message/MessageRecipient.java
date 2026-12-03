package uk.gov.hmcts.reform.pcs.ccd.domain.message;

import lombok.AllArgsConstructor;
import lombok.Getter;
import uk.gov.hmcts.ccd.sdk.api.HasLabel;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;

import java.util.Collection;
import java.util.Optional;

/**
 * Who a message is for: a role, not a person, whose pool gets a task to review it. Judges' roles go to the judges'
 * pool, court staff to theirs; a role without a pool of its own is not offered until it has one.
 */
@Getter
@AllArgsConstructor
public enum MessageRecipient implements HasLabel {
    COURT_STAFF("Court staff", false),
    DISTRICT_JUDGE("District Judge", true),
    CIRCUIT_JUDGE("Circuit Judge", true),
    DEPUTY_DISTRICT_JUDGE("Deputy District Judge", true);

    private final String label;
    private final boolean judicial;

    /**
     * The judge's rank as their role assignments give it: circuit judges, salaried or fee-paid, are given
     * circuit-judge; other fee-paid judges, deputy district judges among them, fee-paid-judge; other salaried judges
     * judge. A judge with none of these, such as one IDAM alone names, has no rank.
     */
    public static Optional<MessageRecipient> judgeOf(Collection<String> roles) {
        if (roles.contains(UserRole.CIRCUIT_JUDGE.getRole())) {
            return Optional.of(CIRCUIT_JUDGE);
        }
        // A fee-paid judge booked to sit is also given judge.
        if (roles.contains(UserRole.FEE_PAID_JUDGE.getRole())) {
            return Optional.of(DEPUTY_DISTRICT_JUDGE);
        }
        if (roles.contains(UserRole.JUDGE.getRole()) || roles.contains(UserRole.LEADERSHIP_JUDGE.getRole())) {
            return Optional.of(DISTRICT_JUDGE);
        }
        return Optional.empty();
    }
}

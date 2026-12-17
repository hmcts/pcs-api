package uk.gov.hmcts.reform.pcs.notify.template;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;

/**
 * The draft enforcement application reminder (HDPI-2544), rendered from the Pebble templates under
 * {@code templates/notify/<language>/enforcement/draft-reminder/}. Warrant and writ differ only in where the footer
 * tells the claimant to look for their court.
 */
@Getter
@RequiredArgsConstructor
public enum EnforcementDraftReminderEmailTemplate implements PebbleEmailTemplate {

    WARRANT(
        "Application saved as draft", "Cais wedi'i gadw fel drafft",
        "enforcement/draft-reminder/warrant"
    ),
    WRIT(
        "Application saved as draft", "Cais wedi'i gadw fel drafft",
        "enforcement/draft-reminder/writ"
    );

    private final String englishSubject;
    private final String welshSubject;
    private final String bodyTemplatePath;

    /**
     * The reminder for the enforcement type: a warrant of restitution uses the warrant reminder, and a writ of
     * restitution the writ reminder.
     */
    public static EnforcementDraftReminderEmailTemplate forType(SelectEnforcementType enforcementType) {
        return switch (enforcementType) {
            case WARRANT, WARRANT_OF_RESTITUTION -> WARRANT;
            case WRIT, WRIT_OF_RESTITUTION -> WRIT;
        };
    }
}

package uk.gov.hmcts.reform.pcs.notify.template;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;

@RequiredArgsConstructor
@Getter
public enum EnforcementEmailTemplate implements PebbleEmailTemplate {

    WARRANT_OF_POSSESSION_SUBMITTED(
        "Request for a warrant of possession received", "Cais am warant meddiannu wedi dod i law",
        "enforcement/submitted/warrant-of-possession-submitted"
    ),
    WRIT_OF_POSSESSION_SUBMITTED(
        "Request for a writ of possession received", "[CY] Request for a writ of possession received",
        "enforcement/submitted/writ-of-possession-submitted"
    );

    private final String englishSubject;
    private final String welshSubject;
    private final String bodyTemplatePath;

}

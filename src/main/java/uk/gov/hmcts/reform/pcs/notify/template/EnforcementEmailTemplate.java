package uk.gov.hmcts.reform.pcs.notify.template;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;

@RequiredArgsConstructor
@Getter
public enum EnforcementEmailTemplate implements PebbleEmailTemplate {

    // TODO HDPI-9859 / HDPI-9860: replace the Welsh subject placeholders with the translations
    WARRANT_OF_POSSESSION_SUBMITTED(
        "Request for a warrant of possession received", "[CY] Request for a warrant of possession received",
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

package uk.gov.hmcts.reform.pcs.notify.template;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;

@RequiredArgsConstructor
@Getter
public enum EnforcementEmailTemplate implements PebbleEmailTemplate {

    // TODO HDPI-9859: replace the Welsh subject placeholder with the translation
    WARRANT_OF_POSSESSION_SUBMITTED(
        "Request for a warrant of possession received", "[CY] Request for a warrant of possession received",
        "enforcement/submitted/warrant-of-possession-submitted"
    );

    private final String englishSubject;
    private final String welshSubject;
    private final String bodyTemplatePath;

}

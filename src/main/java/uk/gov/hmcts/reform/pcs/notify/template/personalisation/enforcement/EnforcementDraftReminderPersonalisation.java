package uk.gov.hmcts.reform.pcs.notify.template.personalisation.enforcement;

import lombok.Builder;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.TemplatePersonalisation;

import java.util.Map;

import static java.util.Objects.requireNonNullElse;

/**
 * Fields for the draft enforcement application reminder (HDPI-2544). The deletion date is sent in English and in
 * Welsh, so the bilingual template can show each in its own half.
 */
@Builder
public class EnforcementDraftReminderPersonalisation implements TemplatePersonalisation {

    private final String firstName;
    private final String lastName;
    private final String caseNumber;
    private final String caseName;
    private final String deletionDate;
    private final String deletionDateCy;
    private final String nextStepUrl;

    @Override
    public Map<String, Object> toMap() {
        return Map.of(
            "firstName", requireNonNullElse(firstName, ""),
            "lastName", requireNonNullElse(lastName, ""),
            "caseNumber", requireNonNullElse(caseNumber, ""),
            "caseName", requireNonNullElse(caseName, ""),
            "deletionDate", requireNonNullElse(deletionDate, ""),
            "deletionDateCy", requireNonNullElse(deletionDateCy, ""),
            "nextStepUrl", requireNonNullElse(nextStepUrl, "")
        );
    }
}

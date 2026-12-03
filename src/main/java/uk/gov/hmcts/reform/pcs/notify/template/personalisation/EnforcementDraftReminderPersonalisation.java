package uk.gov.hmcts.reform.pcs.notify.template.personalisation;

import lombok.Builder;

import java.util.Map;

import static java.util.Objects.requireNonNullElse;

/**
 * Fields for the draft enforcement application reminder (HDPI-2544).
 */
@Builder
public class EnforcementDraftReminderPersonalisation implements TemplatePersonalisation {

    private final String firstName;
    private final String lastName;
    private final String caseNumber;
    private final String caseName;
    private final String deletionDate;
    private final String nextStepUrl;

    @Override
    public Map<String, Object> toMap() {
        return Map.of(
            "firstName", requireNonNullElse(firstName, ""),
            "lastName", requireNonNullElse(lastName, ""),
            "caseNumber", requireNonNullElse(caseNumber, ""),
            "caseName", requireNonNullElse(caseName, ""),
            "deletionDate", requireNonNullElse(deletionDate, ""),
            "nextStepUrl", requireNonNullElse(nextStepUrl, "")
        );
    }
}

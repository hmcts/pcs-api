package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.breathingspace.BreathingSpaceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.BreathingSpaceTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.service.breathingspace.BreathingSpaceService;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Component
@RequiredArgsConstructor
public class BreathingSpaceSummaryView {

    private static final String NOT_PROVIDED = "Not provided";

    private static final DateTimeFormatter DATE_FORMATTER =
        DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);

    private final BreathingSpaceService breathingSpaceService;

    public void setCaseFields(PCSCase pcsCase, long caseReference) {
        breathingSpaceService.getActiveBreathingSpace(caseReference)
            .ifPresent(details -> {
                pcsCase.setBreathingSpaceSummaryDetails(
                    buildTabDetails(details)
                );
                pcsCase.setBreathingSpaceDetails(details);
            });
        pcsCase.setHasActiveBreathingSpace(pcsCase.getBreathingSpaceDetails() == null
            ? YesOrNo.NO
            : YesOrNo.YES
        );
    }

    private BreathingSpaceTabDetails buildTabDetails(BreathingSpaceDetails details) {
        return BreathingSpaceTabDetails.builder()
            .referenceNumber(
                textOrNotProvided(details.getReferenceNumber()))
            .startDate(formatDate(details.getStartDate()))
            .type(details.getType() == null
                      ? NOT_PROVIDED
                      : details.getType().getLabel())
            .expectedEndDate(
                formatDate(details.getExpectedEndDate()))
            .build();
    }

    private String textOrNotProvided(String value) {
        return value == null || value.isBlank()
            ? NOT_PROVIDED
            : value;
    }

    private String formatDate(LocalDate date) {
        return date == null
            ? NOT_PROVIDED
            : date.format(DATE_FORMATTER);
    }
}

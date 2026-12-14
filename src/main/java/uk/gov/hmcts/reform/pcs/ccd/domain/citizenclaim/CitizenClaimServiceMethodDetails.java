package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.SuperBuilder;
import uk.gov.hmcts.ccd.sdk.api.CCD;

import java.time.LocalDate;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

/**
 * The date and details of each way something was served: a notice, or a Welsh contract's written terms or
 * mandatory documents.
 */
@SuperBuilder(toBuilder = true)
@Data
@NoArgsConstructor
public abstract class CitizenClaimServiceMethodDetails {

    private LocalDate postedDate;

    private LocalDate deliveredDate;

    private String handedToName;

    private LocalDate handedDate;

    private String emailedTo;

    private LocalDate emailedDate;

    @CCD(typeOverride = TextArea)
    private String otherElectronicDetails;

    private LocalDate otherElectronicDate;

    @CCD(typeOverride = TextArea)
    private String otherMethodDetails;

    private LocalDate otherMethodDate;

    /**
     * Clears the date and details of every way that is not among the chosen ones.
     */
    protected void clearMethodsOtherThan(Set<CitizenClaimNoticeMethod> chosen) {
        Set<CitizenClaimNoticeMethod> kept = chosen == null ? Set.of() : chosen;
        if (!kept.contains(CitizenClaimNoticeMethod.FIRST_CLASS_POST)) {
            postedDate = null;
        }
        if (!kept.contains(CitizenClaimNoticeMethod.PERMITTED_PLACE)) {
            deliveredDate = null;
        }
        if (!kept.contains(CitizenClaimNoticeMethod.PERSONALLY_HANDED)) {
            handedToName = null;
            handedDate = null;
        }
        if (!kept.contains(CitizenClaimNoticeMethod.EMAIL)) {
            emailedTo = null;
            emailedDate = null;
        }
        if (!kept.contains(CitizenClaimNoticeMethod.OTHER_ELECTRONIC)) {
            otherElectronicDetails = null;
            otherElectronicDate = null;
        }
        if (!kept.contains(CitizenClaimNoticeMethod.OTHER)) {
            otherMethodDetails = null;
            otherMethodDate = null;
        }
    }
}

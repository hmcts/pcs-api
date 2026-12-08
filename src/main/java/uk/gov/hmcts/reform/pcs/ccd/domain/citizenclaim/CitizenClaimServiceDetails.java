package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;

import java.time.LocalDate;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

/**
 * How a document was served on the contract holder in Wales: the written terms of the occupation contract, the energy
 * performance certificate, the gas safety report or the EICR. The same ways, dates and details as serving notice
 * (see {@link CitizenClaimNotice}), so the frontend asks them with the same question.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class CitizenClaimServiceDetails {

    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "CitizenClaimNoticeMethod")
    private Set<CitizenClaimNoticeMethod> methods;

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
     * Clears the date and details of every way that is not ticked.
     */
    @JsonIgnore
    public void clearUnchosenMethods() {
        Set<CitizenClaimNoticeMethod> chosen = methods == null ? Set.of() : methods;
        if (!chosen.contains(CitizenClaimNoticeMethod.FIRST_CLASS_POST)) {
            postedDate = null;
        }
        if (!chosen.contains(CitizenClaimNoticeMethod.PERMITTED_PLACE)) {
            deliveredDate = null;
        }
        if (!chosen.contains(CitizenClaimNoticeMethod.PERSONALLY_HANDED)) {
            handedToName = null;
            handedDate = null;
        }
        if (!chosen.contains(CitizenClaimNoticeMethod.EMAIL)) {
            emailedTo = null;
            emailedDate = null;
        }
        if (!chosen.contains(CitizenClaimNoticeMethod.OTHER_ELECTRONIC)) {
            otherElectronicDetails = null;
            otherElectronicDate = null;
        }
        if (!chosen.contains(CitizenClaimNoticeMethod.OTHER)) {
            otherMethodDetails = null;
            otherMethodDate = null;
        }
    }

}

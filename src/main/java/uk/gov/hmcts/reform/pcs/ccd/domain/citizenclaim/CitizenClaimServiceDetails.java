package uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.NoArgsConstructor;
import lombok.ToString;
import lombok.experimental.SuperBuilder;
import uk.gov.hmcts.ccd.sdk.api.CCD;

import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;

/**
 * How a document was served on the contract holder in Wales: the written terms of the occupation contract, the energy
 * performance certificate, the gas safety report or the EICR. It offers the same ways as serving notice
 * ({@link CitizenClaimNotice}) and shares its dates and details ({@link CitizenClaimServiceMethodDetails}), so the
 * frontend asks them with the same question.
 */
@SuperBuilder(toBuilder = true)
@Data
@EqualsAndHashCode(callSuper = true)
@ToString(callSuper = true)
@NoArgsConstructor
public class CitizenClaimServiceDetails extends CitizenClaimServiceMethodDetails {

    @CCD(typeOverride = MultiSelectList, typeParameterOverride = "CitizenClaimNoticeMethod")
    private Set<CitizenClaimNoticeMethod> methods;

    /**
     * Clears the date and details of every way that is not ticked.
     */
    @JsonIgnore
    public void clearUnchosenMethods() {
        clearMethodsOtherThan(methods);
    }

}

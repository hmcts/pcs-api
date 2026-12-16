package uk.gov.hmcts.reform.pcs.ccd.domain.wales;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;

import java.time.LocalDate;
import java.util.Set;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

/**
 * How a document was served on the contract holder in Wales: the ways it was served, offered as for serving notice,
 * with the date and details of each.
 */
@Builder(toBuilder = true)
@Data
@NoArgsConstructor
@AllArgsConstructor
public class DocumentServiceDetails {

    @CCD(
        label = "How did you serve it?",
        typeOverride = MultiSelectList,
        typeParameterOverride = "NoticeServiceMethod"
    )
    private Set<NoticeServiceMethod> methods;

    @CCD(label = "Date it was posted")
    private LocalDate postedDate;

    @CCD(label = "Date it was delivered")
    private LocalDate deliveredDate;

    @CCD(label = "Name of the person it was handed to")
    private String handedToName;

    @CCD(label = "Date it was handed over")
    private LocalDate handedDate;

    @CCD(label = "Email address it was sent to")
    private String emailedTo;

    @CCD(label = "Date it was emailed")
    private LocalDate emailedDate;

    @CCD(label = "How it was sent", typeOverride = TextArea)
    private String otherElectronicDetails;

    @CCD(label = "Date it was sent")
    private LocalDate otherElectronicDate;

    @CCD(label = "How it was served", typeOverride = TextArea)
    private String otherMethodDetails;

    @CCD(label = "Date it was served")
    private LocalDate otherMethodDate;

    /**
     * Clears the date and details of every way that is not ticked.
     */
    @JsonIgnore
    public void clearUnchosenMethods() {
        Set<NoticeServiceMethod> kept = methods == null ? Set.of() : methods;
        if (!kept.contains(NoticeServiceMethod.FIRST_CLASS_POST)) {
            postedDate = null;
        }
        if (!kept.contains(NoticeServiceMethod.DELIVERED_PERMITTED_PLACE)) {
            deliveredDate = null;
        }
        if (!kept.contains(NoticeServiceMethod.PERSONALLY_HANDED)) {
            handedToName = null;
            handedDate = null;
        }
        if (!kept.contains(NoticeServiceMethod.EMAIL)) {
            emailedTo = null;
            emailedDate = null;
        }
        if (!kept.contains(NoticeServiceMethod.OTHER_ELECTRONIC)) {
            otherElectronicDetails = null;
            otherElectronicDate = null;
        }
        if (!kept.contains(NoticeServiceMethod.OTHER)) {
            otherMethodDetails = null;
            otherMethodDate = null;
        }
    }
}

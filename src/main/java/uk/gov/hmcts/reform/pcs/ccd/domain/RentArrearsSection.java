package uk.gov.hmcts.reform.pcs.ccd.domain;

import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DefendantAccess;
import uk.gov.hmcts.reform.pcs.ccd.annotation.JacksonMoneyGBP;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.TextArea;

/**
 * CCD domain complex type for rent arrears details.
 */
@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class RentArrearsSection {

    public static final String RECOVERY_ATTEMPT_DETAILS_LABEL =
        "Give details of previous steps taken to recover rent arrears";

    @CCD(
        label = "Add document",
        hint = "Upload a document to the system",
        typeOverride = FieldType.Collection,
        typeParameterOverride = "Document"
    )
    private List<ListValue<Document>> statementDocuments;

    @CCD(
        label = "Total rent arrears",
        min = 0,
        typeOverride = FieldType.MoneyGBP,
        access = {DefendantAccess.class}
    )
    @JacksonMoneyGBP
    private BigDecimal total;

    @CCD(label = "Date the rent arrears total was worked out")
    private LocalDate totalDate;

    @CCD(
        label = "Rent arrears on the date notice was served",
        min = 0,
        typeOverride = FieldType.MoneyGBP
    )
    @JacksonMoneyGBP
    private BigDecimal arrearsAtNoticeDate;

    @CCD(label = "How the rent arrears are shown")
    private RentArrearsProofType proofType;

    @CCD(
        label = "Have there been previous steps taken to recover rent arrears?",
        hint = "This includes court proceedings"
    )
    private VerticalYesNo recoveryAttempted;

    @CCD(
        label = RECOVERY_ATTEMPT_DETAILS_LABEL,
        hint = "Enter details of any action you’ve taken to get payment or come to an agreement to clear the "
            + "arrears. If there have been previous court proceedings, include the case numbers.",
        typeOverride = TextArea
    )
    private String recoveryAttemptDetails;
}


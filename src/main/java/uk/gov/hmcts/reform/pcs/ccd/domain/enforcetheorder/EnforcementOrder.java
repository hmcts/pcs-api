package uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.External;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.SolicitorAccess;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PaymentsStatementDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.RawWarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.RawWarrantRestDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrantofrestitution.WarrantOfRestitutionDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.RawWritDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.writ.WritDetails;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;

import java.util.List;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.DynamicRadioList;

/**
 * The main domain model representing an enforcement application.
 */

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonInclude(JsonInclude.Include.NON_NULL)
@SuppressWarnings({"java:S1133", "java:S6355"})
public class EnforcementOrder {

    // Redundant field to support the existing CCD definition, will be removed in the future once the
    // CCD definition is updated to use the new field
    @CCD(
        label = "What do you want to apply for?"
    )
    private SelectEnforcementType selectEnforcementType;

    @CCD(
        label = "What do you want to apply for?",
        typeOverride = DynamicRadioList
    )
    private DynamicStringList chooseEnforcementType;

    @JsonUnwrapped(prefix = "warrant")
    @CCD
    private WarrantDetails warrantDetails;

    @JsonUnwrapped(prefix = "writ")
    @CCD
    private WritDetails writDetails;

    /**
     * Not needed in R1.4
     *
     * @deprecated This field is retained only for backwards compatibility.
     */
    @Deprecated
    @JsonUnwrapped
    @CCD
    private RawWarrantDetails rawWarrantDetails;

    @JsonUnwrapped
    @CCD
    private RawWritDetails rawWritDetails;

    @JsonUnwrapped(prefix = "warrant_rest")
    @CCD
    private WarrantOfRestitutionDetails warrantOfRestitutionDetails;

    @JsonUnwrapped
    @CCD
    private RawWarrantRestDetails rawWarrantRestDetails;

    /**
     * This field is retained only for backwards compatibility.
     *
     * @deprecated As of release 1.4
     */
    @Deprecated
    @CCD(searchable = false)
    @External
    private String warrantFeeAmount;

    @CCD(searchable = false)
    @External
    private String writFeeAmount;

    @CCD(searchable = false)
    @External
    private String gaFeeAmount;

    private String warrantOfRestitutionInfoText;

    /** Whether the case's most recently issued order is a suspended possession order, for enforcement's pages. */
    @CCD(searchable = false)
    private YesOrNo enforcementIsSuspendedOrder;

    @CCD(label = "Are you sure you want to permanently delete this draft application? "
            + "You will no longer be able to view the details in the future.")
    private YesOrNo deleteDraftApplication;

    @CCD(
        label = "Add document",
        hint = "Upload a document to the system",
        access = SolicitorAccess.class
    )
    private List<ListValue<PaymentsStatementDocument>> warrantUploadedDocuments;

    @CCD(
        label = "Add document",
        hint = "Upload a document to the system",
        access = SolicitorAccess.class
    )
    private List<ListValue<PaymentsStatementDocument>> writUploadedDocuments;
}

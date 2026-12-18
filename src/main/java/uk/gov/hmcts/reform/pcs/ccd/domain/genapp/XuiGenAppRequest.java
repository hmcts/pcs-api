package uk.gov.hmcts.reform.pcs.ccd.domain.genapp;

import com.fasterxml.jackson.annotation.JsonIgnore;
import com.fasterxml.jackson.databind.PropertyNamingStrategies;
import com.fasterxml.jackson.databind.annotation.JsonNaming;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import uk.gov.hmcts.ccd.sdk.api.CCD;
import uk.gov.hmcts.ccd.sdk.type.FieldType;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.SolicitorAccess;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.DefendantSolicitorAccess;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.UploadedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementDefendantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;

import java.util.List;

import static uk.gov.hmcts.ccd.sdk.type.FieldType.MultiSelectList;
import static uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo.YES;

@Builder
@Data
@NoArgsConstructor
@AllArgsConstructor
@JsonNaming(PropertyNamingStrategies.UpperCamelCaseStrategy.class)
public class XuiGenAppRequest implements GenAppRequest {

    @CCD(label = "What do you want to apply for?")
    private GenAppType applicationType;

    @CCD(label = "What do you want to apply for?")
    private DefendantGenAppType defendantGenAppType;

    /**
     * No longer set: replaced by genAppTypeOptions. Kept in the definition while pcs-api releases still send it:
     * the pipeline imports this definition before the release that stops sending it is deployed, and CCD rejects
     * callback data with a field its definition lacks. Remove once every environment runs a release without it.
     */
    @CCD(label = "What do you want to apply for?")
    private ClaimantGenAppType claimantGenAppType;

    @CCD(label = "What do you want to apply for?", typeOverride = FieldType.DynamicRadioList)
    private DynamicStringList genAppTypeOptions;

    @CCD(
        label = "Is the defendant’s court hearing in the next 14 days?",
        hint = "This will affect the fee you will invoice to the defendant. "
             + "They will not need to pay a fee if their court hearing is (at least) 14 days away.")
    private VerticalYesNo within14Days;

    @CCD(label = "Does the defendant need help paying the fee for this application?")
    private VerticalYesNo needHwf;

    @CCD(label = "Have they already applied for help with their application fee?")
    private VerticalYesNo appliedForHwf;

    @CCD(
        label = "Enter their Help with Fees reference number",
        hint = "The defendant will have received this number when they applied for Help with Fees. This reference "
             + "must not have been used for a previous application. For example, HWF-A1B-23C",
        max = 60
    )
    private String hwfReference;

    @CCD(
        label = "Have the other parties agreed to this application?",
        hint = "If you ask the court for more than one thing, this answer will apply to all of them"
    )
    private VerticalYesNo otherPartiesAgreed;

    @CCD(label = "Are there any reasons that this application should not be shared with the other parties?")
    private VerticalYesNo withoutNotice;

    @CCD(
        label = "Provide the reason this application should not be shared with the other party",
        typeOverride = FieldType.TextArea,
        max = 6800
    )
    private String withoutNoticeReason;

    @CCD(label = "How would you like to explain your reasons for making this application?")
    private StatementMethod statementMethod;

    @CCD(
        label = "Explain why you are making this application",
        hint = "You can enter up to 6800 characters",
        typeOverride = FieldType.TextArea,
        max = 6800
    )
    private String transferStatement;

    @CCD(
        label = "Detail the draft order the Claimant would like the judge to consider",
        hint = "Set out the full text of the draft order you want the judge to approve for this application. "
            + "Use the same format as when submitting a draft word order (for example, with numbered paragraphs "
            + "and any standard wording).",
        typeOverride = FieldType.RichTextArea,
        max = 30000,
        access = {SolicitorAccess.class, DefendantSolicitorAccess.class},
        inheritAccessFromParent = false
    )
    private String transferDraftOrder;

    @CCD(
        label = "Explain what the defendant wants the court to do, and why",
        typeOverride = FieldType.TextArea,
        max = 6800
    )
    private String whatOrderWanted;

    @CCD(
        label = "Detail the draft order the defendant would like the judge to consider",
        hint = "Set out the full text of the draft order you want the judge to approve for this application. "
            + "Use the same format as when submitting a draft word order (for example, with numbered paragraphs "
            + "and any standard wording).",
        typeOverride = FieldType.RichTextArea,
        access = {SolicitorAccess.class, DefendantSolicitorAccess.class},
        inheritAccessFromParent = false
    )
    private String draftOrderWording;

    @CCD(searchable = false)
    private VerticalYesNo draftOrderWordingAllowed;

    @CCD(
        label = "Do you want to upload documents to support the defendant’s application?"
    )
    private VerticalYesNo hasSupportingDocuments;

    @CCD(
        label = "Add document",
        hint = "Upload a document to the system",
        access = SolicitorAccess.class
    )
    private List<ListValue<UploadedDocument>> uploadedDocuments;

    @CCD(label = "Which language did you use to complete this service?")
    private LanguageUsed languageUsed;

    @CCD(
        typeOverride = MultiSelectList,
        typeParameterOverride = "AgreementDefendantLegalRep"
    )
    protected List<AgreementDefendantLegalRep> agreementDefendantLegalRep;

    @CCD(label = "Completed by")
    protected StatementOfTruthCompletedBy sotCompletedBy;

    @CCD(
        typeOverride = MultiSelectList,
        typeParameterOverride = "StatementOfTruthAgreementClaimant"
    )
    protected List<StatementOfTruthAgreementClaimant> agreementClaimant;

    @CCD(
        typeOverride = MultiSelectList,
        typeParameterOverride = "AgreementClaimantLegalRep"
    )
    protected List<AgreementClaimantLegalRep> agreementClaimantLegalRep;

    @CCD(
        label = "Full name",
        max = 100
    )
    protected String sotFullName;

    @CCD(
        label = "Name of firm",
        max = 100
    )
    protected String sotFirmName;

    @CCD(
        label = "Position or office held",
        max = 100
    )
    protected String sotPositionHeld;

    @CCD(searchable = false)
    private String standardFee;

    @CCD(searchable = false)
    private String maxFee;

    @CCD(searchable = false)
    private VerticalYesNo showHwfScreens;

    private String applicantPartyId;

    @Override
    @JsonIgnore
    public VerticalYesNo getSotAccepted() {
        if (agreementClaimant != null) {
            return agreementClaimant.contains(StatementOfTruthAgreementClaimant.BELIEVE_TRUE) ? YES : null;
        }

        if (agreementClaimantLegalRep != null) {
            return agreementClaimantLegalRep.contains(AgreementClaimantLegalRep.AGREED) ? YES : null;
        }

        if (agreementDefendantLegalRep != null) {
            return agreementDefendantLegalRep.contains(AgreementDefendantLegalRep.AGREED) ? YES : null;
        }

        return null;
    }

}

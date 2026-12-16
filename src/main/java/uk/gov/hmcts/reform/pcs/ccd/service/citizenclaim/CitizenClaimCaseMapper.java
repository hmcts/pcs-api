package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import uk.gov.hmcts.reform.pcs.ccd.domain.wales.WelshCompliance;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import org.apache.commons.lang3.StringUtils;
import org.springframework.util.CollectionUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalDocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

/**
 * Translates a citizen's private landlord claim into the case data a legal representative's claim holds, so the
 * services that turn that data into claim rows serve both journeys. Only the parts those services read are set.
 */
@Component
public class CitizenClaimCaseMapper {

    /**
     * The case data a legal representative's claim holds, for the case creation both journeys share. The claimant
     * and the claimants alongside them are read from the claim itself, as Manage Case has no fields for a
     * claimant who signs in.
     */
    public PCSCase toClaimCase(CitizenPossessionClaim claim, boolean wales) {
        PCSCase.PCSCaseBuilder<?, ?> builder = PCSCase.builder()
            .legislativeCountry(wales ? LegislativeCountry.WALES : LegislativeCountry.ENGLAND)
            // The legal-rep services take their private landlord paths from this answer
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .claimantType(DynamicStringList.builder()
                              .value(DynamicStringListElement.builder()
                                         .code(ClaimantType.PRIVATE_LANDLORD.name())
                                         .label(ClaimantType.PRIVATE_LANDLORD.getLabel())
                                         .build())
                              .build())
            // The eligibility questions turn away a claim against trespassers
            .claimAgainstTrespassers(VerticalYesNo.NO)
            .citizenPossessionClaim(claim)
            .tenancyLicenceDetails(claim.getTenancyLicenceDetails())
            .occupationLicenceDetailsWales(claim.getOccupationLicenceDetailsWales())
            .noticeServed(claim.getNoticeServed())
            .walesNoticeDetails(claim.getWalesNoticeDetails())
            .noticeServedDetails(claim.getNoticeServedDetails())
            .claimantCircumstances(claim.getClaimantCircumstances())
            .defendantCircumstances(defendantCircumstances(claim))
            .additionalReasonsForPossession(claim.getAdditionalReasonsForPossession())
            .wantToUploadDocuments(VerticalYesNo.from(!CollectionUtils.isEmpty(claim.getOtherDocuments())))
            .applicationWithClaim(claim.getApplicationWithClaim())
            .languageUsed(claim.getLanguageUsed())
            .documentsYouveUploaded(claim.getDocumentsYouveUploaded())
            .statementOfTruth(claim.getStatementOfTruth())
            .rentDetails(claim.getRentDetails())
            .rentArrears(claim.getRentArrears())
            .arrearsJudgmentWanted(claim.getArrearsJudgmentWanted())
            // Asked directly only on an assured tenancy; for the others it follows from the grounds chosen
            .claimDueToRentArrears(YesOrNo.from(claim.hasRentArrearsGround()))
            .assuredRentArrearsPossessionGrounds(claim.getAssuredRentArrearsPossessionGrounds())
            .hasOtherAdditionalGrounds(claim.getHasOtherAdditionalGrounds())
            .groundsForPossessionWales(claim.getGroundsForPossessionWales())
            .secureContractGroundsForPossessionWales(claim.getSecureContractGroundsForPossessionWales())
            .groundsReasonsWales(claim.getGroundsReasonsWales());
        if (!wales) {
            builder
                .introductoryDemotedOrOtherGroundsForPossession(claim
                    .getIntroductoryDemotedOrOtherGroundsForPossession())
                .introductoryDemotedOtherGroundReason(claim.getIntroductoryDemotedOtherGroundReason());
        }

        mapDocuments(builder, claim, wales);
        mapDefendants(builder, claim.getDefendants());
        PCSCase claimCase = builder.build();
        claimCase.privateLandlordClaim().setNoticeNotServedReason(claim.getNoticeNotServedReason());
        claimCase.privateLandlordClaim().setWelshCompliance(claim.getWelshCompliance());
        claimCase.privateLandlordClaim().setGroundsForPossession(claim.getGroundsForPossession());
        claimCase.privateLandlordClaim().setAssuredGroundReasons(claim.getAssuredGroundReasons());
        claimCase.privateLandlordClaim().setRegulatedGroundReasons(claim.getRegulatedGroundReasons());
        if (wales && claim.getIntroductoryDemotedOrOtherGroundsForPossession() != null) {
            // An "Other" occupation contract in Wales keeps its grounds where the legal representative's claim does
            claimCase.privateLandlordClaim().setPrivateLandlordOtherContractGroundsWales(
                claim.getIntroductoryDemotedOrOtherGroundsForPossession().getIntroductoryDemotedOrOtherGrounds());
            claimCase.privateLandlordClaim().setPrivateLandlordOtherContractReasonsWales(
                claim.getIntroductoryDemotedOtherGroundReason());
        }
        return claimCase;
    }

    private static DefendantCircumstances defendantCircumstances(CitizenPossessionClaim claim) {
        if (claim.getHasDefendantCircumstancesInfo() == null && claim.getDefendantCircumstancesInfo() == null) {
            return null;
        }
        return DefendantCircumstances.builder()
            .hasDefendantCircumstancesInfo(claim.getHasDefendantCircumstancesInfo())
            .defendantCircumstancesInfo(claim.getDefendantCircumstancesInfo())
            .build();
    }

    private static void mapDefendants(PCSCase.PCSCaseBuilder<?, ?> builder, List<ListValue<DefendantDetails>> items) {
        List<DefendantDetails> defendants = items == null ? List.of() : items.stream()
            .filter(Objects::nonNull)
            .map(ListValue::getValue)
            .filter(Objects::nonNull)
            .toList();
        if (defendants.isEmpty()) {
            return;
        }
        List<DefendantDetails> additional = defendants.subList(1, defendants.size());
        builder.defendant1(defendants.getFirst())
            .addAnotherDefendant(VerticalYesNo.from(!additional.isEmpty()))
            .additionalDefendants(additional.stream()
                                      .map(details -> ListValue.<DefendantDetails>builder()
                                          .id(UUID.randomUUID().toString())
                                          .value(details)
                                          .build())
                                      .toList());
    }

    private static void mapDocuments(
        PCSCase.PCSCaseBuilder<?, ?> builder, CitizenPossessionClaim claim, boolean wales) {
        WelshCompliance compliance = claim.getWelshCompliance();

        // The written terms and the HMO licence have no document type of their own yet, so go in as other documents
        List<ListValue<Document>> otherDocuments = new ArrayList<>();
        if (wales) {
            builder.requiredDocumentsWales(claim.getRequiredDocumentsWales());
            if (compliance != null) {
                addAll(otherDocuments, compliance.getWrittenTermsDocuments());
                addAll(otherDocuments, compliance.getHmoLicenceDocuments());
            }
        }
        addAll(otherDocuments, claim.getOtherDocuments());
        if (!otherDocuments.isEmpty()) {
            builder.additionalDocuments(otherDocuments.stream()
                                            .filter(item -> item != null && item.getValue() != null)
                                            .map(item -> toAdditionalDocument(item.getValue()))
                                            .toList());
        }
    }

    private static void addAll(List<ListValue<Document>> into, List<ListValue<Document>> documents) {
        if (documents != null) {
            into.addAll(documents);
        }
    }

    private static ListValue<AdditionalDocument> toAdditionalDocument(Document document) {
        DynamicListElement otherType = DynamicListElement.builder()
            .code(UUID.randomUUID())
            .label(AdditionalDocumentType.OTHER.getLabel())
            .build();
        return ListValue.<AdditionalDocument>builder()
            .id(UUID.randomUUID().toString())
            .value(AdditionalDocument.builder()
                       .documentType(DynamicList.builder().value(otherType).listItems(List.of(otherType)).build())
                       .document(document)
                       .build())
            .build();
    }

    public static String blankToNull(String text) {
        return StringUtils.isBlank(text) ? null : text;
    }

}

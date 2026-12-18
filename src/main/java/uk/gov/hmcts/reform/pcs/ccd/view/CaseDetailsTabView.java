package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AlternativesToPossession;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantCircumstances;
import uk.gov.hmcts.reform.pcs.ccd.domain.DemotionOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.DemotionOfTenancyHousingAct;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuy;
import uk.gov.hmcts.reform.pcs.ccd.domain.SuspensionOfRightToBuyHousingAct;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.AssuredAdditionalOtherGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.ClaimGroundSummary;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ActionsTakenTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.AntisocialAndConductTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ApplicationsTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.CaseDetailsTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimantCircumstancesTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimantContactTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimantRegistrationAndLicensingTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.DefendantCircumstanceTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.DemotionOfTenancyTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ProhibitedConductStandardContractTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.RequiredDocumentsTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.SuspensionOfRightToBuyTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.TenancyLicenceTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.UnderlesseeOrMortgageInformationTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.UploadedDocumentsChecklistTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.AdditionalDefendantInformationTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.ClaimantInformationTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.DefendantInformationTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.GroundsForPossessionTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.OccupationContractOrLicenceTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.ReasonsForPossessionTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.RentArrearsTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.ASBQuestionsDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceDetailsWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.PeriodicContractTermsWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.AdditionalDefendantInformationTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.PrivateLandlordClaimTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.ClaimantInformationTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.DefendantInformationTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.GroundsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.NoticeDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.ReasonsForPossessionTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.RequiredDocumentsTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.RentArrearsTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.ccd.view.builder.UploadedDocumentsChecklistTabDetailsBuilder;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.domain.AlternativesToPossession.DEMOTION_OF_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.AlternativesToPossession.SUSPENSION_OF_RIGHT_TO_BUY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.ASSURED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.DEMOTED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.EXCLUDED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.FLEXIBLE_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.INTRODUCTORY_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.OTHER;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.REGULATED_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType.SECURE_TENANCY;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.DATE_FORMATTER;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.NO_ANSWER;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.formatSubmittedDate;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.mainClaim;

@AllArgsConstructor
@Component
public class CaseDetailsTabView {

    private final GroundsBuilder groundsBuilder;
    private final RentArrearsTabDetailsBuilder rentArrearsTabDetailsBuilder;
    private final ReasonsForPossessionTabDetailsBuilder reasonsForPossessionTabDetailsBuilder;
    private final ClaimantInformationTabDetailsBuilder claimantInformationTabDetailsBuilder;
    private final DefendantInformationTabDetailsBuilder defendantInformationTabDetailsBuilder;
    private final AdditionalDefendantInformationTabDetailsBuilder additionalDefendantInformationTabDetailsBuilder;
    private final RequiredDocumentsTabDetailsBuilder requiredDocumentsTabDetailsBuilder;
    private final UploadedDocumentsChecklistTabDetailsBuilder uploadedDocumentsChecklistTabDetailsBuilder;
    private final NoticeDetailsBuilder noticeDetailsBuilder;
    private final PrivateLandlordClaimTabDetailsBuilder privateLandlordClaimTabDetailsBuilder;

    public CaseDetailsTab buildCaseDetailsTab(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity, boolean isSubmitted) {
        ClaimTabDetails claimTabDetails = buildClaimTabDetails(pcsCase);
        GroundsForPossessionTabDetails groundsForPossessionTabDetails = buildGroundsForPossessionTabDetails(pcsCase);
        TenancyLicenceTabDetails tenancyLicenceTabDetails = buildTenancyLicenceTabDetails(pcsCase, isSubmitted);
        NoticeTabDetails noticeTabDetails = noticeDetailsBuilder.buildNoticeTabDetails(pcsCase, pcsCaseEntity);
        ActionsTakenTabDetails actionsTakenTabDetails = buildActionsTakenTabDetails(pcsCase, pcsCaseEntity);
        RentArrearsTabDetails rentArrearsTabDetails =
            rentArrearsTabDetailsBuilder.buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, isSubmitted);
        ReasonsForPossessionTabDetails reasonsForPossessionTabDetails =
            reasonsForPossessionTabDetailsBuilder.buildDetailsReasonsForPossession(pcsCase);
        ApplicationsTabDetails applicationsTabDetails = buildApplicationsTabDetails(pcsCase);
        ClaimantInformationTabDetails claimantInformationTabDetails = buildClaimantInformationTabDetails(pcsCase);
        DefendantInformationTabDetails defendantInformationTabDetails =
            defendantInformationTabDetailsBuilder.buildDetailedDefendantDetails(pcsCase);
        UnderlesseeOrMortgageInformationTabDetails underlesseeMortgageOneTabDetails =
            buildUnderlesseeOrMortgageOneInformationTabDetails(pcsCase);
        DemotionOfTenancyTabDetails demotionOfTenancyTabDetails = buildDemotionOfTenancyTabDetails(pcsCase);
        SuspensionOfRightToBuyTabDetails suspensionOfRightToBuyTabDetails =
            buildSuspensionOfRightToBuyTabDetails(pcsCase);
        String dateSubmitted = formatSubmittedDate(pcsCase.getDateSubmitted());
        OccupationContractOrLicenceTabDetails occupationContractLicenceTabDetails =
            buildOccupationContractLicenceTabDetails(pcsCase, isSubmitted);
        AntisocialAndConductTabDetails antisocialAndConductTabDetails = buildAntisocialAndConductTabDetails(pcsCase);
        ProhibitedConductStandardContractTabDetails prohibitedConductStandardContractTabDetails =
            buildProhibitedConductStandardContractTabDetails(pcsCase);
        RequiredDocumentsTabDetails requiredDocumentsTabDetails =
            requiredDocumentsTabDetailsBuilder.buildRequiredDocumentsTabDetails(pcsCase, isSubmitted);
        UploadedDocumentsChecklistTabDetails uploadedDocumentsChecklistTabDetails =
            uploadedDocumentsChecklistTabDetailsBuilder.buildUploadedDocumentsChecklistTabDetails(pcsCase);

        CaseDetailsTab caseDetailsTab = CaseDetailsTab.builder()
            .claimDetails(claimTabDetails)
            .propertyAddress(pcsCase.getPropertyAddress())
            .groundsForPossessionDetails(groundsForPossessionTabDetails)
            .tenancyLicenceDetails(tenancyLicenceTabDetails)
            .noticeDetails(noticeTabDetails)
            .actionsTakenDetails(actionsTakenTabDetails)
            .rentArrearsDetails(rentArrearsTabDetails)
            .reasonsForPossessionDetails(reasonsForPossessionTabDetails)
            .applicationsDetails(applicationsTabDetails)
            .claimantInformation(claimantInformationTabDetails)
            .defendantInformationDetails(defendantInformationTabDetails)
            .mortgageOneDetails(underlesseeMortgageOneTabDetails)
            .demotionOfTenancyDetails(demotionOfTenancyTabDetails)
            .suspensionOfRightToBuyDetails(suspensionOfRightToBuyTabDetails)
            .dateClaimSubmitted(dateSubmitted != null ? dateSubmitted : NO_ANSWER)
            .occupationContractLicenceDetails(occupationContractLicenceTabDetails)
            .antisocialAndConductDetails(antisocialAndConductTabDetails)
            .prohibitedConductStandardContractDetails(prohibitedConductStandardContractTabDetails)
            .requiredDocumentsDetails(requiredDocumentsTabDetails)
            .uploadedDocumentsChecklistDetails(uploadedDocumentsChecklistTabDetails)
            .build();

        if (claimantInformationTabDetails != null) {
            caseDetailsTab.setClaimantAddress(getClaimantAddress(pcsCase));
            caseDetailsTab.setClaimantContactDetails(buildClaimantContactTabDetails(pcsCase));
            caseDetailsTab.setClaimantCircumstances(buildClaimantCircumstancesTabDetails(pcsCase));
            caseDetailsTab
                .setClaimantRegistrationAndLicensingDetails(buildClaimantRegistrationAndLicensingTabDetails(pcsCase));
        }

        if (defendantInformationTabDetails != null) {
            List<ListValue<AdditionalDefendantInformationTabDetails>> additionalDefendantInformationTabDetails =
                additionalDefendantInformationTabDetailsBuilder.buildDetailedAdditionalDefendantsDetails(pcsCase);
            caseDetailsTab.setAdditionalDefendants(additionalDefendantInformationTabDetails);
            caseDetailsTab.setDefendantCircumstanceDetails(buildDefendantCircumstanceTabDetails(pcsCase));
        }

        if (underlesseeMortgageOneTabDetails != null) {
            List<ListValue<UnderlesseeOrMortgageInformationTabDetails>> underlesseeMortgageTabDetailsList =
                buildUnderlesseeMortgageTabDetailsList(pcsCase);
            caseDetailsTab.setMortgageDetails(underlesseeMortgageTabDetailsList);
        }

        privateLandlordClaimTabDetailsBuilder.addCaseDetails(caseDetailsTab, pcsCaseEntity);
        return caseDetailsTab;
    }

    private ClaimTabDetails buildClaimTabDetails(PCSCase pcsCase) {
        String claimantType = pcsCase.getClaimantType() != null
            ? ClaimantType.fromName(pcsCase.getClaimantType().getValueCode()).getLabel() : NO_ANSWER;
        VerticalYesNo trespassClaim = pcsCase.getClaimAgainstTrespassers();

        return ClaimTabDetails.builder()
            .claimantType(claimantType)
            .trespassClaim(trespassClaim != null ? trespassClaim.getLabel() : NO_ANSWER)
            .build();
    }

    private GroundsForPossessionTabDetails buildGroundsForPossessionTabDetails(PCSCase pcsCase) {
        List<ListValue<ClaimGroundSummary>> groundSummaries = pcsCase.getClaimGroundSummaries();
        if (CollectionUtils.isEmpty(groundSummaries)) {
            return GroundsForPossessionTabDetails.builder()
                .grounds(NO_ANSWER)
                .build();
        }

        TenancyLicenceDetails tenancyLicenceDetails = pcsCase.getTenancyLicenceDetails();
        CombinedLicenceType tenancyType = tenancyLicenceDetails != null
            ? tenancyLicenceDetails.combinedLicenceType() : null;
        String otherGroundsDescription = "";

        if (tenancyType == INTRODUCTORY_TENANCY || tenancyType == DEMOTED_TENANCY || tenancyType == EXCLUDED_TENANCY
            || tenancyType == OTHER) {
            otherGroundsDescription = groundSummaries.stream().filter(
                claimGroundSummaryListValue -> {
                    ClaimGroundSummary claimGroundSummary = claimGroundSummaryListValue.getValue();
                    return claimGroundSummary.getCode().equals(IntroductoryDemotedOrOtherGrounds.OTHER.name());
                })
                .map(ListValue::getValue)
                .map(ClaimGroundSummary::getDescription)
                .findFirst()
                .orElse("");
        } else if (tenancyType == ASSURED_TENANCY || tenancyType == SECURE_TENANCY
            || tenancyType == FLEXIBLE_TENANCY) {
            otherGroundsDescription = groundSummaries.stream().filter(
                    claimGroundSummaryListValue -> {
                        ClaimGroundSummary claimGroundSummary = claimGroundSummaryListValue.getValue();
                        return claimGroundSummary.getCode().equals(AssuredAdditionalOtherGround.OTHER.name());
                    })
                .map(ListValue::getValue)
                .map(ClaimGroundSummary::getDescription)
                .findFirst()
                .orElse("");
        } else if (tenancyType == REGULATED_TENANCY || pcsCase.getLegislativeCountry() == LegislativeCountry.WALES) {
            otherGroundsDescription = groundSummaries.stream()
                .map(ListValue::getValue)
                .filter(summary -> summary.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_OTHER
                    && PrivateLandlordAssuredGround.OTHER.name().equals(summary.getCode()))
                .map(ClaimGroundSummary::getDescription)
                .findFirst()
                .orElse("");
        }

        return GroundsForPossessionTabDetails
            .builder()
            .grounds(groundsBuilder.getGrounds(pcsCase))
            .otherGroundsDescription(otherGroundsDescription)
            .build();
    }

    private TenancyLicenceTabDetails buildTenancyLicenceTabDetails(PCSCase pcsCase, boolean isSubmitted) {
        if (pcsCase.getLegislativeCountry() != LegislativeCountry.ENGLAND) {
            return null;
        }

        TenancyLicenceDetails tenancyLicenceDetails = pcsCase.getTenancyLicenceDetails();
        if (tenancyLicenceDetails == null) {
            return TenancyLicenceTabDetails.builder()
                .typeOfTenancyLicence(NO_ANSWER)
                .tenancyLicenceDate(NO_ANSWER)
                .hasCopyOfTenancyLicence(NO_ANSWER)
                .build();
        }

        String tenancyTypeLabel = tenancyLicenceDetails.tenancyTypeLabel();
        LocalDate tenancyDate = tenancyLicenceDetails.getTenancyLicenceDate();
        VerticalYesNo hasTenancyLicence = tenancyLicenceDetails.getHasCopyOfTenancyLicence();
        List<ListValue<Document>> documents = tenancyLicenceDetails.getTenancyLicenceDocuments();

        if (isSubmitted) {
            tenancyLicenceDetails.setTenancyLicenceDocuments(null);
        }

        return TenancyLicenceTabDetails.builder()
            .typeOfTenancyLicence(tenancyTypeLabel != null ? tenancyTypeLabel : NO_ANSWER)
            .tenancyLicenceDescription(tenancyLicenceDetails.otherTenancyTypeDetails())
            .tenancyLicenceDate(tenancyDate != null ? tenancyDate.format(DATE_FORMATTER) : NO_ANSWER)
            .hasCopyOfTenancyLicence(hasTenancyLicence != null ? hasTenancyLicence.getLabel() : NO_ANSWER)
            .tenancyLicenceDocuments(documents)
            .reasonsForNoTenancyLicenceDocuments(tenancyLicenceDetails.getReasonsForNoTenancyLicenceDocuments())
            .build();
    }

    private ActionsTakenTabDetails buildActionsTakenTabDetails(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        VerticalYesNo preactionProtocol = pcsCase.getPreActionProtocolCompleted();
        VerticalYesNo mediationAttempted = pcsCase.getMediationAttempted();
        VerticalYesNo settlementAttempted = pcsCase.getSettlementAttempted();
        String noPreactionExplanation = null;

        if (preactionProtocol == VerticalYesNo.NO) {
            noPreactionExplanation = pcsCase.getPreActionProtocolIncompleteExplanation();
        }

        // A private landlord is never asked about the pre-action protocol; a null row is not shown on the tab.
        boolean privateLandlord = mainClaim(pcsCaseEntity)
            .map(ClaimEntity::isPrivateLandlordClaim)
            .orElseGet(() -> ClaimantType.isPrivateLandlord(ClaimantType.fromSelection(pcsCase.getClaimantType())));
        String preactionProtocolFollowed = privateLandlord ? null
            : preactionProtocol != null ? preactionProtocol.getLabel() : NO_ANSWER;

        return ActionsTakenTabDetails.builder()
            .preactionProtocolFollowed(preactionProtocolFollowed)
            .preActionProtocolIncompleteExplanation(noPreactionExplanation)
            .mediationAttempted(mediationAttempted != null ? mediationAttempted.getLabel() : NO_ANSWER)
            .settlementAttempted(settlementAttempted != null ? settlementAttempted.getLabel() : NO_ANSWER)
            .build();
    }

    private ApplicationsTabDetails buildApplicationsTabDetails(PCSCase pcsCase) {
        VerticalYesNo applicationWithClaim = pcsCase.getApplicationWithClaim();
        String planToMakeGeneralApplication = applicationWithClaim != null
            ? applicationWithClaim.getLabel() : NO_ANSWER;

        return ApplicationsTabDetails.builder()
            .planToMakeGeneralApplication(planToMakeGeneralApplication)
            .build();
    }

    private ClaimantInformationTabDetails buildClaimantInformationTabDetails(PCSCase pcsCase) {
        return claimantInformationTabDetailsBuilder.createSummaryClaimantTabDetails(pcsCase);
    }

    private AddressUK getClaimantAddress(PCSCase pcsCase) {
        List<ListValue<Party>> claimants = pcsCase.getAllClaimants();
        ClaimantContactPreferences claimantContactPreferences = pcsCase.getClaimantContactPreferences();
        AddressUK address = null;

        if (!CollectionUtils.isEmpty(claimants)) {
            Party claimant = claimants.getFirst().getValue();
            address = claimant.getAddress();
        } else if (claimantContactPreferences != null) {
            YesOrNo orgAddressFound = claimantContactPreferences.getOrgAddressFound();
            VerticalYesNo correctClaimantAddress = claimantContactPreferences.getIsCorrectClaimantContactAddress();
            if (orgAddressFound == YesOrNo.YES && correctClaimantAddress == VerticalYesNo.YES) {
                address = claimantContactPreferences.getOrganisationAddress();
            } else {
                address = claimantContactPreferences.getOverriddenClaimantContactAddress();
            }
        }

        if (address != null) {
            return address;
        }

        return AddressUK.builder()
            .addressLine1(NO_ANSWER)
            .postTown(NO_ANSWER)
            .postCode(NO_ANSWER)
            .country(NO_ANSWER)
            .build();
    }

    private ClaimantContactTabDetails buildClaimantContactTabDetails(PCSCase pcsCase) {
        List<ListValue<Party>> claimants = pcsCase.getAllClaimants();
        ClaimantContactPreferences claimantContactPreferences = pcsCase.getClaimantContactPreferences();
        String emailAddress = null;
        String phoneNumber = null;
        VerticalYesNo phoneNumberProvided = null;

        if (!CollectionUtils.isEmpty(claimants)) {
            Party claimant = claimants.getFirst().getValue();
            emailAddress = claimant.getEmailAddress();
            phoneNumberProvided = claimant.getPhoneNumberProvided();

            if (phoneNumberProvided == VerticalYesNo.YES) {
                phoneNumber = claimant.getPhoneNumber();
            }
        } else if (claimantContactPreferences != null) {
            VerticalYesNo isCorrectClaimantContactEmail = claimantContactPreferences.getIsCorrectClaimantContactEmail();
            emailAddress = isCorrectClaimantContactEmail == VerticalYesNo.YES
                ? claimantContactPreferences.getClaimantContactEmail() :
                claimantContactPreferences.getOverriddenClaimantContactEmail();
            phoneNumberProvided = claimantContactPreferences.getClaimantProvidePhoneNumber();
            if (phoneNumberProvided == VerticalYesNo.YES) {
                phoneNumber = claimantContactPreferences.getClaimantContactPhoneNumber();
            }
        }


        return ClaimantContactTabDetails.builder()
            .emailAddress(emailAddress != null ? emailAddress : NO_ANSWER)
            .phoneNumberProvided(phoneNumberProvided != null ? phoneNumberProvided.getLabel() : NO_ANSWER)
            .phoneNumber(phoneNumber)
            .build();
    }

    private ClaimantCircumstancesTabDetails buildClaimantCircumstancesTabDetails(PCSCase pcsCase) {
        ClaimantCircumstances claimantCircumstances = pcsCase.getClaimantCircumstances();

        if (claimantCircumstances == null) {
            return ClaimantCircumstancesTabDetails.builder()
                .claimantCircumstancesGiven(NO_ANSWER)
                .build();
        }
        VerticalYesNo claimantCircumstancesGiven = claimantCircumstances.getClaimantCircumstancesSelect();
        String claimantCircumstancesDetails = null;

        if (claimantCircumstancesGiven == VerticalYesNo.YES) {
            claimantCircumstancesDetails = claimantCircumstances.getClaimantCircumstancesDetails();
        }

        return ClaimantCircumstancesTabDetails.builder()
            .claimantCircumstancesGiven(
                claimantCircumstancesGiven != null ? claimantCircumstancesGiven.getLabel() : NO_ANSWER
            )
            .claimantCircumstancesDetails(claimantCircumstancesDetails)
            .build();
    }

    private DefendantCircumstanceTabDetails buildDefendantCircumstanceTabDetails(PCSCase pcsCase) {
        DefendantCircumstances defendantCircumstances = pcsCase.getDefendantCircumstances();
        String circumstances = null;
        VerticalYesNo circumstancesGiven = null;

        if (defendantCircumstances != null) {
            circumstancesGiven = defendantCircumstances.getHasDefendantCircumstancesInfo();
            circumstances = defendantCircumstances.getDefendantCircumstancesInfo();
        }


        return DefendantCircumstanceTabDetails.builder()
            .defendantCircumstancesGiven(circumstancesGiven != null ? circumstancesGiven.getLabel() : NO_ANSWER)
            .defendantCircumstances(circumstances)
            .build();
    }

    private UnderlesseeOrMortgageInformationTabDetails buildUnderlesseeOrMortgageOneInformationTabDetails(
        PCSCase pcsCase
    ) {
        List<ListValue<Party>> underlesseeMortgageParties = pcsCase.getAllUnderlesseeOrMortgagees();
        if (CollectionUtils.isEmpty(underlesseeMortgageParties)) {
            return null;
        }

        return buildUnderlesseeMortgageTabDetails(underlesseeMortgageParties.getFirst());
    }

    private List<ListValue<UnderlesseeOrMortgageInformationTabDetails>> buildUnderlesseeMortgageTabDetailsList(
        PCSCase pcsCase
    ) {
        List<ListValue<Party>> underlesseeMortgageParties = pcsCase.getAllUnderlesseeOrMortgagees();
        if (CollectionUtils.isEmpty(underlesseeMortgageParties) || underlesseeMortgageParties.size() < 2) {
            return List.of();
        }

        return underlesseeMortgageParties.stream()
            .skip(1)
            .map(this::buildUnderlesseeMortgageTabDetails)
            .map(details ->
                     ListValue.<UnderlesseeOrMortgageInformationTabDetails>builder().value(details).build()
            ).toList();
    }

    private UnderlesseeOrMortgageInformationTabDetails buildUnderlesseeMortgageTabDetails(
        ListValue<Party> underlesseeMortgageePartyListValue
    ) {
        Party underlesseeMortgageeParty = underlesseeMortgageePartyListValue.getValue();
        VerticalYesNo nameKnown = underlesseeMortgageeParty.getNameKnown();
        String name = nameKnown == VerticalYesNo.YES ? underlesseeMortgageeParty.getOrgName() : null;
        VerticalYesNo addressKnown = underlesseeMortgageeParty.getAddressKnown();
        AddressUK address = addressKnown == VerticalYesNo.YES ? underlesseeMortgageeParty.getAddress() : null;

        return UnderlesseeOrMortgageInformationTabDetails.builder()
            .nameKnown(nameKnown != null ? nameKnown.getLabel() : NO_ANSWER)
            .name(name)
            .addressKnown(addressKnown != null ? addressKnown.getLabel() : NO_ANSWER)
            .address(address)
            .build();
    }

    private DemotionOfTenancyTabDetails buildDemotionOfTenancyTabDetails(PCSCase pcsCase) {
        Set<AlternativesToPossession> alternativesToPossessionSet = pcsCase.getAlternativesToPossession();

        if (
            CollectionUtils.isEmpty(alternativesToPossessionSet)
            || !alternativesToPossessionSet.contains(DEMOTION_OF_TENANCY)
        ) {
            return null;
        }

        DemotionOfTenancy demotionOfTenancy = pcsCase.getDemotionOfTenancy();
        if (demotionOfTenancy == null) {
            return DemotionOfTenancyTabDetails.builder()
                .housingAct(NO_ANSWER)
                .statementOfExpressTermsServed(NO_ANSWER)
                .reasons(NO_ANSWER)
                .build();
        }

        DemotionOfTenancyHousingAct housingAct = demotionOfTenancy.getHousingAct();
        VerticalYesNo statementOfExpressTermsServed = demotionOfTenancy.getStatementOfExpressTermsServed();
        String statementOfExpressTermsDetails = null;

        if (statementOfExpressTermsServed == VerticalYesNo.YES) {
            statementOfExpressTermsDetails = demotionOfTenancy.getStatementOfExpressTermsDetails();
        }
        String reason = demotionOfTenancy.getReason();

        return DemotionOfTenancyTabDetails.builder()
            .housingAct(housingAct != null ? housingAct.getLabel() : NO_ANSWER)
            .statementOfExpressTermsServed(
                statementOfExpressTermsServed != null ? statementOfExpressTermsServed.getLabel() : NO_ANSWER
            )
            .terms(statementOfExpressTermsDetails)
            .reasons(reason != null ? reason : NO_ANSWER)
            .build();
    }

    private SuspensionOfRightToBuyTabDetails buildSuspensionOfRightToBuyTabDetails(PCSCase pcsCase) {
        Set<AlternativesToPossession> alternativesToPossessionSet = pcsCase.getAlternativesToPossession();
        if (
            CollectionUtils.isEmpty(alternativesToPossessionSet)
            || !alternativesToPossessionSet.contains(SUSPENSION_OF_RIGHT_TO_BUY)
        ) {
            return null;
        }

        SuspensionOfRightToBuy suspensionOfRightToBuyDemotionOfTenancy = pcsCase.getSuspensionOfRightToBuy();
        if (suspensionOfRightToBuyDemotionOfTenancy == null) {
            return SuspensionOfRightToBuyTabDetails.builder()
                .housingAct(NO_ANSWER)
                .reasons(NO_ANSWER)
                .build();
        }

        SuspensionOfRightToBuyHousingAct housingAct = suspensionOfRightToBuyDemotionOfTenancy.getHousingAct();
        String reason = suspensionOfRightToBuyDemotionOfTenancy.getReason();

        return SuspensionOfRightToBuyTabDetails.builder()
            .housingAct(housingAct != null ? housingAct.getLabel() : NO_ANSWER)
            .reasons(reason != null ? reason : NO_ANSWER)
            .build();
    }

    private OccupationContractOrLicenceTabDetails buildOccupationContractLicenceTabDetails(
        PCSCase pcsCase,
        boolean isSubmitted
    ) {
        if (pcsCase.getLegislativeCountry() != LegislativeCountry.WALES) {
            return null;
        }

        OccupationLicenceDetailsWales occupationLicenceDetailsWales = pcsCase.getOccupationLicenceDetailsWales();
        if (occupationLicenceDetailsWales == null) {
            return OccupationContractOrLicenceTabDetails.builder()
                .agreementType(NO_ANSWER)
                .agreementStartDate(NO_ANSWER)
                .documentsPlaceholder(NO_ANSWER)
                .build();
        }

        OccupationLicenceTypeWales agreementType = occupationLicenceDetailsWales.getOccupationLicenceTypeWales();
        LocalDate startDate = occupationLicenceDetailsWales.getLicenceStartDate();
        List<ListValue<Document>> documents = occupationLicenceDetailsWales.getLicenceDocuments();

        if (isSubmitted) {
            occupationLicenceDetailsWales.setLicenceDocuments(null);
        }

        return OccupationContractOrLicenceTabDetails.builder()
            .agreementType(agreementType != null ? agreementType.getLabel() : NO_ANSWER)
            .agreementTypeDescription(
                agreementType == OccupationLicenceTypeWales.OTHER
                    ? occupationLicenceDetailsWales.getOtherLicenceTypeDetails() : null
            )
            .agreementStartDate(startDate != null ? startDate.format(DATE_FORMATTER) : NO_ANSWER)
            .documents(documents)
            .documentsPlaceholder(CollectionUtils.isEmpty(documents) ? NO_ANSWER : null)
            .build();
    }

    private ClaimantRegistrationAndLicensingTabDetails buildClaimantRegistrationAndLicensingTabDetails(
        PCSCase pcsCase
    ) {
        if (pcsCase.getLegislativeCountry() != LegislativeCountry.WALES) {
            return null;
        }

        if (pcsCase.getFeatureFlags() == null
            || pcsCase.getFeatureFlags().getRelease1dot4Enabled() != VerticalYesNo.NO) {
            return null;
        }

        VerticalYesNo isExemptLandlord = pcsCase.getIsExemptLandlord();

        return ClaimantRegistrationAndLicensingTabDetails.builder()
            .isExemptLandlord(isExemptLandlord != null ? isExemptLandlord.getLabel() : NO_ANSWER)
            .build();
    }

    private AntisocialAndConductTabDetails buildAntisocialAndConductTabDetails(PCSCase pcsCase) {
        if (
            pcsCase.getLegislativeCountry() != LegislativeCountry.WALES
                || pcsCase.getShowASBQuestionsPageWales() != YesOrNo.YES
        ) {
            return null;
        }

        ASBQuestionsDetailsWales asbQuestionsDetailsWales = pcsCase.getAsbQuestionsWales();
        if (asbQuestionsDetailsWales == null) {
            return AntisocialAndConductTabDetails.builder()
                .antiSocialBehaviour(NO_ANSWER)
                .propertyUsedIllegally(NO_ANSWER)
                .otherProhibitedConduct(NO_ANSWER)
                .build();
        }

        VerticalYesNo antiSocialBehaviour = asbQuestionsDetailsWales.getAntisocialBehaviour();
        VerticalYesNo propertyUsedIllegally = asbQuestionsDetailsWales.getIllegalPurposesUse();
        VerticalYesNo otherProhibitedConduct = asbQuestionsDetailsWales.getOtherProhibitedConduct();
        String antiSocialBehaviourDetails = null;
        String propertyUsedIllegallyDetails = null;
        String otherProhibitedConductDetails = null;

        if (antiSocialBehaviour == VerticalYesNo.YES) {
            antiSocialBehaviourDetails = asbQuestionsDetailsWales.getAntisocialBehaviourDetails();
        }

        if (propertyUsedIllegally == VerticalYesNo.YES) {
            propertyUsedIllegallyDetails = asbQuestionsDetailsWales.getIllegalPurposesUseDetails();
        }

        if (otherProhibitedConduct == VerticalYesNo.YES) {
            otherProhibitedConductDetails = asbQuestionsDetailsWales.getOtherProhibitedConductDetails();
        }

        return AntisocialAndConductTabDetails.builder()
            .antiSocialBehaviour(antiSocialBehaviour != null ? antiSocialBehaviour.getLabel() : NO_ANSWER)
            .propertyUsedIllegally(propertyUsedIllegally != null ? propertyUsedIllegally.getLabel() : NO_ANSWER)
            .otherProhibitedConduct(otherProhibitedConduct != null ? otherProhibitedConduct.getLabel() : NO_ANSWER)
            .antiSocialBehaviourDetails(antiSocialBehaviourDetails)
            .propertyUsedIllegallyDetails(propertyUsedIllegallyDetails)
            .otherProhibitedConductDetails(otherProhibitedConductDetails)
            .build();
    }

    private ProhibitedConductStandardContractTabDetails buildProhibitedConductStandardContractTabDetails(
        PCSCase pcsCase
    ) {
        VerticalYesNo prohibitedConduct = pcsCase.getProhibitedConductWalesClaim();
        if (pcsCase.getLegislativeCountry() != LegislativeCountry.WALES || prohibitedConduct == null) {
            return null;
        }

        ProhibitedConductStandardContractTabDetails prohibitedConductStandardContractTabDetails =
            ProhibitedConductStandardContractTabDetails.builder()
                .seekingProhibitedConductStandardContract(prohibitedConduct.getLabel())
                .build();

        PeriodicContractTermsWales periodicContractTermsWales = pcsCase.getPeriodicContractTermsWales();

        if (periodicContractTermsWales != null && prohibitedConduct == VerticalYesNo.YES) {
            String prohibitedConductWalesClaimDetails = pcsCase.getProhibitedConductWalesClaimDetails();
            prohibitedConductStandardContractTabDetails.setWhyMakingClaim(prohibitedConductWalesClaimDetails);

            VerticalYesNo agreedTerms = periodicContractTermsWales.getAgreedTermsOfPeriodicContract();
            prohibitedConductStandardContractTabDetails
                .setAgreedTerms(agreedTerms != null ? agreedTerms.getLabel() : NO_ANSWER);

            if (agreedTerms == VerticalYesNo.YES) {
                prohibitedConductStandardContractTabDetails
                    .setTermDetails(periodicContractTermsWales.getDetailsOfTerms());
            }
        }

        return prohibitedConductStandardContractTabDetails;
    }
}

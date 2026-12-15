package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import feign.FeignException;
import jakarta.persistence.PersistenceException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.payments.response.PaymentServiceResponse;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimHelpWithFees;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNotice;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimOtherInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentArrears;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.IntroductoryDemotedOrOtherGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.HelpWithFeesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.citizenclaim.CitizenClaimSubmissionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim.CitizenClaimSubmissionRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseFlagService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.exception.IdamException;
import uk.gov.hmcts.reform.pcs.feesandpay.exception.FeeNotFoundException;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeDetails;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeeType;
import uk.gov.hmcts.reform.pcs.feesandpay.model.FeesAndPayTaskData;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType.CLAIM;

/**
 * Creates a citizen private-landlord claim through the case creation a legal representative's claim uses, and
 * raises the claim-issue fee service request.
 */
@Slf4j
@Service
public class CitizenPossessionClaimSubmitService {

    private final PcsCaseService pcsCaseService;
    private final PcsCaseRepository pcsCaseRepository;
    private final PartyService partyService;
    private final CaseFlagService caseFlagService;
    private final CitizenClaimCaseMapper caseMapper;
    private final AddressMapper addressMapper;
    private final CitizenClaimSubmissionRepository submissionRepository;
    private final FeeService feeService;
    private final PaymentService paymentService;
    private final ObjectMapper objectMapper;
    private final Clock utcClock;

    public CitizenPossessionClaimSubmitService(PcsCaseService pcsCaseService,
                                               PcsCaseRepository pcsCaseRepository,
                                               PartyService partyService,
                                               CaseFlagService caseFlagService,
                                               CitizenClaimCaseMapper caseMapper,
                                               AddressMapper addressMapper,
                                               CitizenClaimSubmissionRepository submissionRepository,
                                               FeeService feeService,
                                               PaymentService paymentService,
                                               @Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper,
                                               Clock utcClock) {
        this.pcsCaseService = pcsCaseService;
        this.pcsCaseRepository = pcsCaseRepository;
        this.partyService = partyService;
        this.caseFlagService = caseFlagService;
        this.caseMapper = caseMapper;
        this.addressMapper = addressMapper;
        this.submissionRepository = submissionRepository;
        this.feeService = feeService;
        this.paymentService = paymentService;
        this.objectMapper = objectMapper;
        this.utcClock = utcClock;
    }

    /**
     * The outcome of a submit: the fee's service request, or none when Help with Fees covers the claim fee.
     */
    public record SubmittedClaim(String serviceRequestReference, FeeDetails feeDetails) {

        public static SubmittedClaim withHelpWithFees() {
            return new SubmittedClaim(null, null);
        }

        public boolean paymentRequired() {
            return serviceRequestReference != null;
        }
    }

    /**
     * Writes and flushes the claim, then raises its fee service request, inside the submit
     * transaction, so a Payments failure rolls the claim back with the rest of the event and a
     * database failure surfaces before Payments is called. Only the answers that apply to the claim
     * are mapped (no arrears details without a rent arrears ground, no notice details unless notice
     * was served); the submitted answers are kept in full.
     *
     * @throws CitizenClaimPaymentUnavailableException if the Fees Register or Payments call failed
     */
    public SubmittedClaim submit(PcsCaseEntity pcsCaseEntity, CitizenPossessionClaim answers,
                                 CitizenPossessionClaim applicable) {
        final long caseReference = pcsCaseEntity.getCaseReference();
        final CitizenPossessionClaim claim = answers.toBuilder()
            .propertyAddress(addressMapper.toAddressUK(pcsCaseEntity.getPropertyAddress()))
            .draftVersion(null)
            .confirmedSections(null)
            .saveForLater(null)
            .build();
        final String submittedAnswers = writeSubmittedAnswers(claim);
        final boolean wales = pcsCaseEntity.getLegislativeCountry() == LegislativeCountry.WALES;
        final PartyEntity claimant = claimCreator(pcsCaseEntity);

        PCSCase claimCase = caseMapper.toClaimCase(applicable, wales);
        claimCase.setPropertyAddress(claim.getPropertyAddress());
        pcsCaseService.allocateRegionId(claimCase);
        pcsCaseService.createMainClaimOnCase(caseReference, claimCase);
        recordClaimantSupport(claimant, applicable.getOtherInformation(), caseReference);

        ClaimEntity claimEntity = pcsCaseEntity.getMainClaim();
        recordAnswersTheCaseDataHasNoFieldFor(claimEntity, pcsCaseEntity, applicable, wales);
        submissionRepository.save(CitizenClaimSubmissionEntity.builder()
                                      .claim(claimEntity)
                                      .submittedClaim(submittedAnswers)
                                      .build());
        pcsCaseRepository.flush();

        CitizenClaimHelpWithFees helpWithFees = applicable.getHelpWithFees();
        if (helpWithFees != null && helpWithFees.isReferenceProvided()) {
            return recordHelpWithFees(claimEntity, claimant, helpWithFees.getHwfReference());
        }
        return createClaimServiceRequest(caseReference, claimant);
    }

    private static PartyEntity claimCreator(PcsCaseEntity pcsCaseEntity) {
        return pcsCaseEntity.getParties().stream()
            .filter(PartyEntity::isClaimCreator)
            .findFirst()
            .orElseThrow(() -> new IllegalStateException(
                "No claimant party on case " + pcsCaseEntity.getCaseReference()));
    }

    /**
     * The support the claimant asked for in the citizen service, recorded as their party's flags as the defendant's
     * response records the defendant's.
     */
    private void recordClaimantSupport(PartyEntity claimant, CitizenClaimOtherInformation otherInformation,
                                       long caseReference) {
        if (otherInformation != null) {
            caseFlagService.saveReasonableAdjustmentFlags(claimant, otherInformation.getSupportFlags(), caseReference);
        }
    }

    /**
     * What a citizen claim records that a legal representative's claim has no case data for: whether a claim on a
     * tenancy other than an assured one is for rent arrears, the rent arrears dates and proof, the type of notice
     * served in England, whether a Wales occupation contract is held, when the statement of truth was signed, and
     * the reasons given for grounds a legal representative is not asked a reason for.
     */
    private void recordAnswersTheCaseDataHasNoFieldFor(ClaimEntity claimEntity, PcsCaseEntity pcsCaseEntity,
                                                       CitizenPossessionClaim applicable, boolean wales) {
        claimEntity.setDueToRentArrears(YesOrNo.from(applicable.hasRentArrearsGround()));

        RentArrearsEntity rentArrears = claimEntity.getRentArrears();
        CitizenClaimRentArrears rentArrearsAnswers = applicable.getRentArrears();
        if (rentArrears != null && rentArrearsAnswers != null) {
            rentArrears.setTotalRentArrearsDate(rentArrearsAnswers.getCurrentArrearsDate());
            rentArrears.setArrearsAtNoticeDate(rentArrearsAnswers.getArrearsAtNoticeDate());
            rentArrears.setProofType(rentArrearsAnswers.getProofType());
        }

        NoticeOfPossessionEntity notice = claimEntity.getNoticeOfPossession();
        CitizenClaimNotice noticeAnswers = applicable.getNotice();
        if (!wales && notice != null && noticeAnswers != null && noticeAnswers.getNoticeServed() == VerticalYesNo.YES) {
            notice.setNoticeType(CitizenClaimCaseMapper.noticeTypeDescription(noticeAnswers));
        }

        TenancyLicenceEntity tenancyLicence = pcsCaseEntity.getTenancyLicence();
        CitizenClaimTenancy tenancy = applicable.getTenancy();
        if (wales && tenancyLicence != null && tenancy != null) {
            tenancyLicence.setHasCopyOfTenancyLicence(tenancy.getTenancyAgreementAvailable());
            tenancyLicence.setReasonsForNoTenancyLicence(tenancy.getNoTenancyAgreementReason());
        }

        StatementOfTruthEntity statementOfTruth = claimEntity.getStatementOfTruth();
        if (statementOfTruth != null) {
            statementOfTruth.setCompletedDate(LocalDateTime.now(utcClock));
        }

        recordUnaskedGroundReasons(claimEntity, applicable, wales);
    }

    /**
     * A legal representative gives the antisocial behaviour details of a Wales claim on their own pages, and no
     * reason for rent arrears on an excluded tenancy; a citizen gives a reason for each.
     */
    private static void recordUnaskedGroundReasons(ClaimEntity claimEntity, CitizenPossessionClaim applicable,
                                                   boolean wales) {
        CitizenClaimGrounds grounds = applicable.getGrounds();
        if (grounds == null) {
            return;
        }
        if (wales) {
            String antisocialGround = DiscretionaryGroundWales.ANTISOCIAL_BEHAVIOUR_S157.name();
            setReasonOnGround(claimEntity, antisocialGround, grounds.walesReasonsByGround().get(antisocialGround));
        } else if (applicable.isExcludedTenancy() && grounds.getHasExcludedGrounds() == VerticalYesNo.YES
            && Set.of(IntroductoryDemotedOrOtherGrounds.RENT_ARREARS).equals(grounds.getExcludedGrounds())) {
            setReasonOnGround(claimEntity, IntroductoryDemotedOrOtherGrounds.RENT_ARREARS.name(),
                              CitizenClaimCaseMapper.blankToNull(grounds.getExcludedReason()));
        }
    }

    private static void setReasonOnGround(ClaimEntity claimEntity, String code, String reason) {
        if (reason == null) {
            return;
        }
        claimEntity.getClaimGrounds().stream()
            .filter(ground -> code.equals(ground.getCode()))
            .forEach(ground -> ground.setReason(reason));
    }

    /**
     * No service request is made. The reference is kept in the help_with_fees table, linked from a claim fee payment
     * that has no service request reference.
     */
    private SubmittedClaim recordHelpWithFees(ClaimEntity claimEntity, PartyEntity claimant, String hwfReference) {
        HelpWithFeesEntity helpWithFeesEntity = new HelpWithFeesEntity();
        helpWithFeesEntity.setHwfReference(canonicalHwfReference(hwfReference));
        claimEntity.addFeePayment(FeePaymentEntity.builder()
                                      .party(claimant)
                                      .paymentCallbackHandlerType(CLAIM)
                                      .helpWithFees(helpWithFeesEntity)
                                      .build());
        pcsCaseRepository.flush();
        return SubmittedClaim.withHelpWithFees();
    }

    /**
     * The reference as HWF-XXX-XXX, uppercase, whatever spacing, case and hyphens the claimant typed. A reference
     * not in that shape, which the validator refuses, is kept trimmed.
     */
    private static String canonicalHwfReference(String reference) {
        String compact = StringUtils.remove(StringUtils.deleteWhitespace(reference), '-').toUpperCase(Locale.ROOT);
        if (compact.length() != 9 || !compact.startsWith("HWF")) {
            return reference.trim();
        }
        return "HWF-" + compact.substring(3, 6) + "-" + compact.substring(6);
    }

    private SubmittedClaim createClaimServiceRequest(long caseReference, PartyEntity claimant) {
        FeeDetails feeDetails;
        try {
            feeDetails = feeService.getFee(FeeType.CASE_ISSUE_FEE);
        } catch (FeeNotFoundException e) {
            throw new CitizenClaimPaymentUnavailableException(caseReference, e);
        }
        FeesAndPayTaskData taskData = FeesAndPayTaskData.builder()
            .feeDetails(feeDetails)
            .ccdCaseNumber(String.valueOf(caseReference))
            .caseReference(caseReference)
            .responsiblePartyId(claimant.getId())
            .responsiblePartyName(partyService.getPartyName(claimant))
            .paymentCallbackHandlerType(CLAIM)
            .build();
        PaymentServiceResponse serviceRequest;
        try {
            // Payments has no lookup by case, so if the submit rolls back after this call succeeds the
            // service request it created is orphaned in Payments, and a retry raises a second one.
            serviceRequest = paymentService.createServiceRequest(taskData);
        } catch (FeignException | IdamException | DataAccessException | PersistenceException e) {
            throw new CitizenClaimPaymentUnavailableException(caseReference, e);
        }
        if (StringUtils.isBlank(serviceRequest.getServiceRequestReference())) {
            throw new CitizenClaimPaymentUnavailableException(
                caseReference, new IllegalStateException("Payments returned no service request reference"));
        }
        return new SubmittedClaim(serviceRequest.getServiceRequestReference(), feeDetails);
    }

    private String writeSubmittedAnswers(CitizenPossessionClaim claim) {
        try {
            return objectMapper.writeValueAsString(claim);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to serialise the submitted citizen claim", e);
        }
    }

}

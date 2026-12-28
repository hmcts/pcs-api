package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.HelpWithFeesReference;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.HelpWithFeesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.feesandpay.FeePaymentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyType;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNoteService;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.PossessionAlternativesService;
import uk.gov.hmcts.reform.pcs.ccd.service.RentArrearsService;
import uk.gov.hmcts.reform.pcs.ccd.service.StatementOfTruthService;
import uk.gov.hmcts.reform.pcs.ccd.service.TenancyLicenceService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.util.DailyRentDetails;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.feesandpay.model.PaymentCallbackHandlerType;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.N5FeeReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimCaseNote;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperGroundReasons;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperGrounds;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Makes the case for a paper claim from the answers a caseworker confirmed, in the same tables a claim made through
 * the service uses, through the same services: the property and its court on the case, the claimant and defendants as
 * parties on a new claim, the tenancy with its rent, the rent arrears, the statement of truth, Help with Fees and the
 * scan as a document of the claim.
 */
@Service
@RequiredArgsConstructor
public class ScanReviewService {

    private static final Set<NoticeServiceMethod> SERVED_AT_A_TIME = EnumSet.of(
        NoticeServiceMethod.PERSONALLY_HANDED, NoticeServiceMethod.EMAIL, NoticeServiceMethod.OTHER_ELECTRONIC,
        NoticeServiceMethod.OTHER);
    private static final Pattern PHONE_SEPARATORS = Pattern.compile("[\\s\\-()]");

    private final PcsCaseService pcsCaseService;
    private final ClaimRepository claimRepository;
    private final PartyRepository partyRepository;
    private final DocumentRepository documentRepository;
    private final PartyService partyService;
    private final TenancyLicenceService tenancyLicenceService;
    private final RentArrearsService rentArrearsService;
    private final AddressMapper addressMapper;
    private final MoneyFormatter moneyFormatter;
    private final PaperScanService paperScanService;
    private final StatementOfTruthService statementOfTruthService;
    private final CaseNoteService caseNoteService;
    private final PossessionAlternativesService possessionAlternativesService;

    @Transactional
    public void createClaim(long caseReference, PaperScanSnapshot scan, PCSCase reviewed) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.createCaseFromPaperScan(caseReference);

        pcsCaseEntity.setPropertyAddress(addressMapper.toAddressEntityAndNormalise(reviewed.getPropertyAddress()));
        pcsCaseEntity.setLegislativeCountry(reviewed.getLegislativeCountry());
        allocateCaseManagementLocation(pcsCaseEntity, reviewed);

        PaperClaimReviewRequest answers = scan.answers();
        PaperGrounds.Family family = groundsFamily(answers);
        Map<String, String> reasons = PaperGroundReasons.resolve(answers).byGround();
        List<ClaimGroundEntity> grounds = PaperGrounds.entities(family, answers.grounds(),
                                                                answers.otherGroundDescription(), reasons);

        ClaimEntity claim = ClaimEntity.builder()
            .claimantType(ClaimantType.fromSelection(reviewed.getClaimantType()))
            .dueToRentArrears(dueToRentArrears(family, grounds))
            .additionalDefendants(reviewed.getAddAnotherDefendant())
            .claimantCircumstancesProvided(reviewed.getClaimantCircumstances() == null ? null
                : reviewed.getClaimantCircumstances().getClaimantCircumstancesSelect())
            .claimantCircumstances(reviewed.getClaimantCircumstances() == null ? null
                : reviewed.getClaimantCircumstances().getClaimantCircumstancesDetails())
            .defendantCircumstancesProvided(reviewed.getDefendantCircumstances() == null ? null
                : reviewed.getDefendantCircumstances().getHasDefendantCircumstancesInfo())
            .defendantCircumstances(reviewed.getDefendantCircumstances() == null ? null
                : reviewed.getDefendantCircumstances().getDefendantCircumstancesInfo())
            .underlesseeOrMortgagee(reviewed.getHasUnderlesseeOrMortgagee())
            .additionalUnderlesseesOrMortgagees(reviewed.getAddAdditionalUnderlesseeOrMortgagee())
            .build();
        claim.setStatementOfTruth(statementOfTruth(reviewed, answers.statementOfTruth()));
        pcsCaseEntity.addClaim(claim);
        claim.addClaimGrounds(grounds);
        claim.setRentArrears(rentArrearsService.createRentArrearsEntity(reviewed));
        claim.setPossessionAlternativesEntity(
            possessionAlternativesService.createPossessionAlternativesEntity(reviewed));
        claim.setNoticeOfPossession(noticeOfPossession(answers));
        claimRepository.save(claim);

        PartyEntity claimant = claimantParty(pcsCaseEntity);
        applyClaimant(claimant, answers.claimant(), answers.contact());
        applyContactDetails(claimant, answers.contact());
        claimant.setNameOverridden(YesOrNo.NO);
        claim.addParty(partyRepository.save(claimant), PartyRole.CLAIMANT);
        Optional.ofNullable(answers.additionalClaimants()).orElse(List.of()).forEach(additional -> {
            PartyEntity party = new PartyEntity();
            party.setRemoved(false);
            applyClaimant(party, additional, answers.contact());
            pcsCaseEntity.addParty(party);
            claim.addParty(partyRepository.save(party), PartyRole.CLAIMANT);
        });

        recordHelpWithFees(claim, claimant, answers.fees());

        partyService.createDefendants(reviewed).forEach(defendant -> {
            pcsCaseEntity.addParty(defendant);
            claim.addParty(defendant, PartyRole.DEFENDANT);
        });
        partyService.createUnderlesseeOrMortgagees(reviewed).forEach(underlessee -> {
            pcsCaseEntity.addParty(underlessee);
            claim.addParty(underlessee, PartyRole.UNDERLESSEE_OR_MORTGAGEE);
        });

        DailyRentDetails.calculate(reviewed.getRentDetails(), moneyFormatter);
        TenancyLicenceEntity tenancy = tenancyLicenceService.createTenancyLicenceEntity(reviewed);
        useRentOnTheForm(tenancy, reviewed.getRentDetails());
        pcsCaseEntity.setTenancyLicence(tenancy);
        pcsCaseService.applyCaseTypeKeys(pcsCaseEntity, claim);

        DocumentEntity document = scanDocument(scan);
        document.setClaim(claim);
        pcsCaseEntity.addDocument(document);
        documentRepository.save(document);
        claim.addClaimDocuments(List.of(document));

        List<String> notes = PaperClaimCaseNote.notes(answers);
        if (!notes.isEmpty()) {
            caseNoteService.addCaseNotes(pcsCaseEntity, notes);
        }

        paperScanService.markCaseCreated(scan.id(), pcsCaseEntity);
    }

    /**
     * The notice that was served, as the online claim keeps a notice that names its type: the type, the day it was
     * served, and the way it was served when that is known, which is also kept as a method of service of a private
     * landlord's claim.
     */
    private static NoticeOfPossessionEntity noticeOfPossession(PaperClaimReviewRequest answers) {
        PaperClaimReviewRequest.Notice notice = answers.particulars() == null ? null
            : answers.particulars().notice();
        if (notice == null || notice.served() == null) {
            return null;
        }
        NoticeOfPossessionEntity entity = new NoticeOfPossessionEntity();
        entity.setNoticeServed(YesOrNo.from(notice.served()));
        if (!notice.served()) {
            return entity;
        }
        entity.setNoticeType(NoticeServedDetails.builder()
                                 .noticeType(NoticeType.valueOf(notice.type()))
                                 .otherNoticeTypeDetails(notice.otherTypeDetails())
                                 .build().noticeTypeDescription());
        LocalDate served = LocalDate.parse(notice.dateServed());
        NoticeServiceMethod method = StringUtils.isBlank(notice.serviceMethod()) ? null
            : NoticeServiceMethod.valueOf(notice.serviceMethod());
        if (method != null && SERVED_AT_A_TIME.contains(method)) {
            entity.setNoticeDateTime(served.atStartOfDay());
        } else {
            entity.setNoticeDate(served);
        }
        if (method != null) {
            entity.setServingMethod(method);
            if (ClaimantType.PRIVATE_LANDLORD.name().equals(answers.claimantType())) {
                entity.addServiceMethod(NoticeServiceMethodEntity.builder()
                                            .method(method).servedDate(served).displayOrder(1).build());
            }
        }
        return entity;
    }

    /**
     * The statement of truth as the online claim saves it. The date it was signed on the form is kept as the date it
     * was completed.
     */
    private StatementOfTruthEntity statementOfTruth(PCSCase reviewed,
                                                    PaperClaimReviewRequest.StatementOfTruth signed) {
        StatementOfTruthEntity statement = statementOfTruthService.createStatementOfTruthEntity(reviewed);
        if (statement != null && signed != null && StringUtils.isNotBlank(signed.dateSigned())) {
            statement.setCompletedDate(LocalDate.parse(signed.dateSigned()).atStartOfDay());
        }
        return statement;
    }

    /**
     * Help with Fees applied for online is kept as the online claim keeps it: the reference in the help_with_fees
     * table, linked from a claim fee payment that has no service request reference. The other ways of paying the
     * fee have no place on the online claim, and stay in the answers saved on the scan.
     */
    private static void recordHelpWithFees(ClaimEntity claim, PartyEntity claimant,
                                           PaperClaimReviewRequest.Fees fees) {
        if (fees == null || !N5FeeReason.HWF_ONLINE.name().equals(fees.notIncludedReason())) {
            return;
        }
        HelpWithFeesEntity helpWithFees = new HelpWithFeesEntity();
        helpWithFees.setHwfReference(HelpWithFeesReference.canonicalReference(fees.helpWithFeesReference()));
        claim.addFeePayment(FeePaymentEntity.builder()
                                .party(claimant)
                                .paymentCallbackHandlerType(PaymentCallbackHandlerType.CLAIM)
                                .helpWithFees(helpWithFees)
                                .build());
    }

    private static DocumentEntity scanDocument(PaperScanSnapshot scan) {
        return DocumentEntity.builder()
            .url(scan.documentUrl())
            .binaryUrl(scan.documentBinaryUrl())
            .documentId(scan.documentId())
            .fileName(scan.documentFileName())
            .type(DocumentType.OTHER)
            .categoryId(CaseFileCategory.STATEMENTS_OF_CASE.getId())
            .hashToken(scan.documentHashToken())
            .build();
    }

    // A caseworker who says the worked-out daily charge is not correct enters the daily rate to use instead.
    private static void useRentOnTheForm(TenancyLicenceEntity tenancy, RentDetails rent) {
        if (tenancy != null && rent != null && rent.getPerDayCorrect() == VerticalYesNo.NO
            && rent.getFrequency() != RentPaymentFrequency.OTHER && rent.getAmendedDailyCharge() != null) {
            tenancy.setRentPerDay(rent.getAmendedDailyCharge());
        }
    }

    private void allocateCaseManagementLocation(PcsCaseEntity pcsCaseEntity, PCSCase reviewed) {
        reviewed.setRegionId(null);
        reviewed.setCaseManagementLocationNumber(null);
        pcsCaseService.allocateRegionId(reviewed);
        pcsCaseEntity.setRegionId(reviewed.getRegionId());
        pcsCaseEntity.setBaseLocation(reviewed.getCaseManagementLocationNumber());
        pcsCaseEntity.setCaseManagementLocation(reviewed.getCaseManagementLocationNumber());
    }

    private PartyEntity claimantParty(PcsCaseEntity pcsCaseEntity) {
        return partyService.findClaimantStub(pcsCaseEntity)
            .orElseGet(() -> {
                PartyEntity stub = partyService.createUnaffiliatedClaimantStub();
                pcsCaseEntity.addParty(stub);
                return stub;
            });
    }

    private static PaperGrounds.Family groundsFamily(PaperClaimReviewRequest answers) {
        PaperClaimReviewRequest.Tenancy tenancy = answers.tenancy();
        return PaperGrounds.family(answers.legislativeCountry(), tenancy.type(), tenancy.walesType(),
                                   answers.claimantType())
            .orElseThrow(() -> new IllegalStateException("No grounds for the answers of a reviewed paper claim"));
    }

    private static YesOrNo dueToRentArrears(PaperGrounds.Family family, List<ClaimGroundEntity> grounds) {
        if (!PaperGrounds.asksIfDueToRentArrears(family)) {
            return null;
        }
        return grounds.stream().anyMatch(ClaimGroundEntity::getIsRentArrears) ? YesOrNo.YES : YesOrNo.NO;
    }

    /**
     * The claimant as the online claim saves a claimant that a legal representative or a private landlord names: the
     * address written for them is their registered address, and the address documents are sent to is the one given for
     * documents, else their own.
     */
    private void applyClaimant(PartyEntity party, PaperClaimReviewRequest.Claimant claimant,
                               PaperClaimReviewRequest.Contact contact) {
        AddressUK own = claimant.address() == null ? null : claimant.address().toAddressUK();
        boolean documentsElsewhere = contact != null && contact.address() != null && !contact.address().isBlank();
        party.setRegisteredAddress(partyService.mapAddress(own));
        party.setAddress(partyService.mapAddress(documentsElsewhere ? contact.address().toAddressUK() : own));
        party.setNameKnown(VerticalYesNo.YES);
        if (PaperClaimReviewRequest.Claimant.ORGANISATION.equals(claimant.type())) {
            party.setType(PartyType.ORGANISATION);
            party.setOrgName(claimant.organisationName());
        } else {
            party.setType(PartyType.INDIVIDUAL);
            party.setFirstName(claimant.firstName());
            party.setLastName(claimant.lastName());
        }
    }

    private static void applyContactDetails(PartyEntity claimant, PaperClaimReviewRequest.Contact contact) {
        if (contact == null) {
            return;
        }
        claimant.setEmailAddress(StringUtils.trimToNull(contact.email()));
        String phone = StringUtils.trimToNull(PHONE_SEPARATORS.matcher(StringUtils.defaultString(contact.phoneNumber()))
                                                  .replaceAll(""));
        claimant.setPhoneNumberProvided(VerticalYesNo.from(phone != null));
        claimant.setPhoneNumber(phone);
    }
}

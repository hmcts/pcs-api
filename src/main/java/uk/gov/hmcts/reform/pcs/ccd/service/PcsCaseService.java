package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.CollectionUtils;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.domain.PartySupport;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseHardDeleteRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim.CitizenClaimSubmissionRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyContactDetailsRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.legalrepresentative.ClaimPartyOrganisationRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.routing.RentSectionRoutingService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.exception.CaseNotFoundException;
import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.PostCodeCourtService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.DefendantSupportEligibilityResolver;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.UUID;
import java.util.Set;
import java.util.function.BooleanSupplier;
import java.util.Objects;

import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.PROVIDER_OF_SOCIAL_HOUSING;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.COMMUNITY_LANDLORD;
import static uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType.PRIVATE_LANDLORD;

@Service
@Slf4j
@AllArgsConstructor
public class PcsCaseService {

    private static final String SOCIAL_LANDLORD_RENT_ARREARS_KEY = "AAA3-RA-SL";
    private static final String SOCIAL_LANDLORD_NON_RENT_ARREARS_KEY = "AAA3-RNA-SL";
    private static final String PRIVATE_LANDLORD_RENT_ARREARS_KEY = "AAA3-RA-PL";
    private static final String PRIVATE_LANDLORD_NON_RENT_ARREARS_KEY = "AAA3-RNA-PL";

    private final PcsCaseRepository pcsCaseRepository;
    private final PcsCaseHardDeleteRepository pcsCaseHardDeleteRepository;
    private final NotificationRepository notificationRepository;
    private final ClaimPartyOrganisationRepository claimPartyOrganisationRepository;
    private final ClaimPartyContactDetailsRepository claimPartyContactDetailsRepository;
    private final CitizenClaimSubmissionRepository citizenClaimSubmissionRepository;
    private final ClaimService claimService;
    private final PartyService partyService;
    private final DocumentService documentService;
    private final DocumentImportService documentImportService;
    private final TenancyLicenceService tenancyLicenceService;
    private final AddressMapper addressMapper;
    private final CaseLinkService caseLinkService;
    private final CaseFlagService caseFlagService;
    private final PostCodeCourtService postCodeCourtService;
    private final LocationReferenceService locationReferenceService;
    private final SecurityContextService securityContextService;
    private final DefendantSupportEligibilityResolver defendantSupportEligibilityResolver;
    private final FeatureToggleService featureToggleService;
    private final PrivateLandlordTenancyAnswersCleaner privateLandlordTenancyAnswersCleaner;
    private final RentSectionRoutingService rentSectionRoutingService;

    public PcsCaseEntity createCase(long caseReference, AddressUK propertyAddress,
                                    LegislativeCountry legislativeCountry) {

        Objects.requireNonNull(propertyAddress, "Property address must be provided to create a case");
        Objects.requireNonNull(legislativeCountry, "Legislative country must be provided to create a case");

        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setCaseReference(caseReference);
        pcsCaseEntity.setPropertyAddress(addressMapper.toAddressEntityAndNormalise(propertyAddress));
        pcsCaseEntity.setLegislativeCountry(legislativeCountry);

        partyService.createClaimantStub(pcsCaseEntity);

        return pcsCaseRepository.save(pcsCaseEntity);
    }

    /**
     * Creates a case from a scanned paper claim. The property address, legislative country and parties are not known
     * until a caseworker has reviewed the scan, so the case starts with only a claimant placeholder.
     */
    public PcsCaseEntity createCaseFromPaperScan(long caseReference) {
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setCaseReference(caseReference);
        pcsCaseEntity.addParty(partyService.createUnaffiliatedClaimantStub());
        return pcsCaseRepository.save(pcsCaseEntity);
    }

    @Transactional
    public void createMainClaimOnCase(long caseReference, PCSCase pcsCase) {
        if (pcsCase.isPrivateLandlordCase()) {
            privateLandlordTenancyAnswersCleaner.clearStaleAnswers(pcsCase, rentSectionRoutingService);
            recordNoUnderlesseeOrMortgagee(pcsCase);
        }
        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);
        ClaimEntity claimEntity = claimService.createMainClaimEntity(pcsCase);
        List<DocumentEntity> documentEntities = documentService.createAllDocuments(pcsCase, pcsCaseEntity);
        documentEntities.forEach(doc -> doc.setClaim(claimEntity));
        pcsCaseEntity.addDocuments(documentEntities);
        claimEntity.addClaimDocuments(documentEntities);
        pcsCaseEntity.addClaim(claimEntity);
        partyService.createAllParties(pcsCase, pcsCaseEntity, claimEntity);
        pcsCaseEntity.setTenancyLicence(tenancyLicenceService.createTenancyLicenceEntity(pcsCase));
        pcsCaseEntity.setRegionId(pcsCase.getRegionId());
        pcsCaseEntity.setBaseLocation(pcsCase.getCaseManagementLocationNumber());
        pcsCaseEntity.setCaseManagementLocation(pcsCase.getCaseManagementLocationNumber());

        applyCaseTypeKeys(pcsCaseEntity, claimEntity);

        pcsCaseRepository.save(pcsCaseEntity);
    }

    public void applyCaseTypeKeys(PcsCaseEntity pcsCaseEntity, ClaimEntity claimEntity) {
        if (featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)) {
            setCaseTypeKeys(pcsCaseEntity, claimEntity.getClaimantType(), () -> isRentArrearsClaim(claimEntity));
        }
    }

    /**
     * For a claim that has no claim grounds to say whether it is for rent arrears, such as one made from a paper form.
     */
    public void applyCaseTypeKeys(PcsCaseEntity pcsCaseEntity, ClaimantType claimantType, boolean rentArrears) {
        if (featureToggleService.isEnabled(FeatureFlag.HMC_INTEGRATION)) {
            setCaseTypeKeys(pcsCaseEntity, claimantType, () -> rentArrears);
        }
    }

    private void setCaseTypeKeys(PcsCaseEntity pcsCaseEntity, ClaimantType claimantType,
                                BooleanSupplier rentArrears) {
        String caseTypeKey = caseTypeKey(claimantType, rentArrears);
        pcsCaseEntity.setCaseTypeKey(caseTypeKey);
        pcsCaseEntity.setCaseSubtypeKey(caseTypeKey);
    }
    
    // Manage Case drops answers on hidden pages at submit, so the No is recorded here, not by a mid-event.
    private void recordNoUnderlesseeOrMortgagee(PCSCase pcsCase) {
        pcsCase.setHasUnderlesseeOrMortgagee(VerticalYesNo.NO);
        pcsCase.setUnderlesseeOrMortgagee1(null);
        pcsCase.setAddAdditionalUnderlesseeOrMortgagee(null);
        pcsCase.setAdditionalUnderlesseeOrMortgagee(null);
    }

    public void patchCaseFlags(long caseReference, PCSCase pcsCase) {
        if (pcsCase == null) {
            throw new IllegalArgumentException("PCSCase cannot be null");
        }

        patchCaseFlags(caseReference, pcsCase, pcsCase.getParties());
    }

    public void patchCaseFlags(long caseReference, PCSCase pcsCase, List<ListValue<Party>> parties) {
        if (pcsCase == null) {
            throw new IllegalArgumentException("PCSCase cannot be null");
        }
        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);

        if (pcsCase.getCaseFlags() != null && pcsCase.getCaseFlags().getDetails() != null) {
            List<CaseFlagEntity> mergedFlagDetails = caseFlagService.mergeCaseFlags(pcsCase.getCaseFlags(),
                                                                                    pcsCaseEntity);

            pcsCaseEntity.getCaseFlags().clear();
            pcsCaseEntity.getCaseFlags().addAll(mergedFlagDetails);
        }

        if (parties != null) {
            caseFlagService.mergePartyFlags(parties, pcsCaseEntity.getParties());
        }
    }

    public void patchSupportFlags(long caseReference, PCSCase pcsCase) {
        if (pcsCase == null) {
            throw new IllegalArgumentException("PCSCase cannot be null");
        }
        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);

        if (pcsCase.getPartySupport() != null) {
            String authenticatedUserId = securityContextService.getCurrentUserId();
            caseFlagService.mergePartySupportFlags(
                pcsCase.getPartySupport(),
                pcsCaseEntity.getParties(),
                authenticatedUserId,
                defendantSupportEligibilityResolver
                    .resolveEligibleDefendantPartyIds(pcsCaseEntity, authenticatedUserId));
        }
    }

    public void retainEligibleDefendantSupport(long caseReference, PCSCase pcsCase) {
        List<ListValue<PartySupport>> partySupport = pcsCase.getPartySupport();
        if (partySupport == null) {
            return;
        }

        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);
        Set<UUID> eligiblePartyIds = defendantSupportEligibilityResolver
            .resolveEligibleDefendantPartyIds(pcsCaseEntity, securityContextService.getCurrentUserId());

        pcsCase.setPartySupport(partySupport.stream()
                                    .filter(listValue -> isEligible(listValue, eligiblePartyIds))
                                    .toList());
    }

    private boolean isEligible(ListValue<PartySupport> listValue, Set<UUID> eligiblePartyIds) {
        if (listValue.getId() == null) {
            return false;
        }

        try {
            return eligiblePartyIds.contains(UUID.fromString(listValue.getId()));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    public void patchReviewedSupportFlags(long caseReference, List<ListValue<PartySupport>> reviewedSupport) {
        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);

        if (reviewedSupport != null) {
            caseFlagService.applyReviewedSupportFlags(reviewedSupport, pcsCaseEntity.getParties());
        }
    }

    public PcsCaseEntity loadCase(long caseReference) {
        return pcsCaseRepository.findByCaseReference(caseReference)
            .orElseThrow(() -> new CaseNotFoundException(caseReference));
    }

    @Transactional
    public void deleteCase(long caseReference) {
        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);
        UUID caseId = pcsCaseEntity.getId();
        notificationRepository.deleteByPcsCase_Id(caseId);
        claimPartyOrganisationRepository.deleteByParty_PcsCase_Id(caseId);
        claimPartyContactDetailsRepository.deleteByPcsCase_Id(caseId);
        citizenClaimSubmissionRepository.deleteByClaim_PcsCase_Id(caseId);
        pcsCaseHardDeleteRepository.deleteBlockingDependencies(caseId);
        pcsCaseRepository.delete(pcsCaseEntity);
        log.debug("Deleted case with reference: {}", caseReference);
    }

    @Transactional
    public List<String> getDocumentUrls(long caseReference) {
        List<DocumentEntity> documents = loadCase(caseReference).getDocuments();
        if (!CollectionUtils.isEmpty(documents)) {
            return documents.stream().map(DocumentEntity::getUrl).toList();
        }
        return List.of();
    }

    public void deleteDocumentsFromCdam(List<String> documents, long caseReference) {
        documents.forEach(documentImportService::deleteDocument);
        log.debug("Deleted documents for case with reference: {}", caseReference);
    }

    public void allocateCaseManagementLocation(PCSCase pcsCase) {
        Integer caseManagementLocation =
            postCodeCourtService.getCourtManagementLocation(pcsCase.getPropertyAddress().getPostCode(),
                                                            pcsCase.getLegislativeCountry());
        log.debug("Setting caseManagementLocationNumber to: {}", caseManagementLocation);
        pcsCase.setCaseManagementLocationNumber(caseManagementLocation);
    }

    // Entity-based overload for the testing-support issue shortcut, which works from a persisted
    // case reference (the PCSCase overload runs in-memory during a CCD event).
    public void allocateCaseManagementLocation(long caseReference) {
        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);
        Integer epimsId =
            postCodeCourtService.getCourtManagementLocation(
                pcsCaseEntity.getPropertyAddress().getPostcode(),
                pcsCaseEntity.getLegislativeCountry()
            );
        if (epimsId != null) {
            pcsCaseEntity.setCaseManagementLocation(epimsId);
        }
    }

    public void allocateRegionId(PCSCase pcsCase) {
        allocateCaseManagementLocation(pcsCase);
        if (pcsCase.getCaseManagementLocationNumber() != null) {
            log.debug("Calling locationReferenceService.getCourtVenues(...) with {}",
                     pcsCase.getCaseManagementLocationNumber());
            List<CourtVenue> courtVenues = locationReferenceService
                .getCourtVenues(List.of(pcsCase.getCaseManagementLocationNumber()));
            log.debug("Court venues are : {}", courtVenues);
            if (!CollectionUtils.isEmpty(courtVenues)) {
                Integer regionId = Integer.valueOf(courtVenues.getFirst().regionId());
                pcsCase.setRegionId(regionId);
            }
        }
    }

    public void patchCaseLinks(long caseReference, PCSCase pcsCase) {
        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);

        log.info("Patching linked cases for {}", caseReference);
        if (pcsCase.getCaseLinks() != null) {
            caseLinkService.mergeCaseLinks(pcsCase.getCaseLinks(), pcsCaseEntity);
        }
    }

    public void setCaseIssuedDate(long caseReference) {
        PcsCaseEntity pcsCaseEntity = loadCase(caseReference);
        claimService.setClaimIssuedDate(pcsCaseEntity.getClaims().getFirst());
    }

    public ClaimEntity retrieveClaimEntity(Long caseReference) {
        PcsCaseEntity pcsCaseEntity = this.loadCase(caseReference);
        // Assuming 1 claim per PcsCase
        return pcsCaseEntity.getClaims().getFirst();
    }

    /**
     * The HMC case type for the claim, from the AAA3 "caseType" list in Common Reference Data. Each case type
     * there has one sub type with the same key, so the caller uses it for both.
     */
    private String caseTypeKey(ClaimantType claimantType, BooleanSupplier rentArrears) {
        if (claimantType == PROVIDER_OF_SOCIAL_HOUSING || claimantType == COMMUNITY_LANDLORD) {
            return rentArrears.getAsBoolean()
                ? SOCIAL_LANDLORD_RENT_ARREARS_KEY
                : SOCIAL_LANDLORD_NON_RENT_ARREARS_KEY;
        }
        if (claimantType == PRIVATE_LANDLORD) {
            return rentArrears.getAsBoolean()
                ? PRIVATE_LANDLORD_RENT_ARREARS_KEY
                : PRIVATE_LANDLORD_NON_RENT_ARREARS_KEY;
        }
        return null;
    }

    private static boolean isRentArrearsClaim(ClaimEntity claim) {
        return claim.getClaimGrounds() != null && claim.getClaimGrounds().stream()
            .anyMatch(ground -> Boolean.TRUE.equals(ground.getIsRentArrears()));
    }
}

package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentStatement;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.citizenclaim.CitizenClaimSubmissionEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.citizenclaim.CitizenClaimSubmissionRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimApplicableAnswers;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenPossessionClaimCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.document.model.rentstatement.RentStatementPayload;

import java.util.List;
import java.util.Objects;
import java.util.Optional;

/**
 * Transactional reads and writes for claim form generation, separated from the orchestration in
 * {@link ClaimFormService} so the Docmosis render runs outside any transaction. The payload is built
 * in a read-only transaction (so the builder can read lazy JPA relations), and the rendered document
 * is attached in a short write transaction. Both phases re-check idempotency so a re-run never
 * attaches a second pack.
 */
@Service
public class ClaimFormPersistenceService {

    private final PcsCaseService pcsCaseService;
    private final ClaimFormPayloadBuilder payloadBuilder;
    private final DocumentImportService documentImportService;
    private final ClaimActivityLogService claimActivityLogService;
    private final CitizenClaimSubmissionRepository submissionRepository;
    private final RentStatementBuilder rentStatementBuilder;
    private final DocumentRepository documentRepository;
    private final ObjectMapper objectMapper;
    private final CitizenPossessionClaimApplicableAnswers applicableAnswers;
    private final boolean welshRentStatementEnabled;

    public ClaimFormPersistenceService(PcsCaseService pcsCaseService,
                                       ClaimFormPayloadBuilder payloadBuilder,
                                       DocumentImportService documentImportService,
                                       ClaimActivityLogService claimActivityLogService,
                                       CitizenClaimSubmissionRepository submissionRepository,
                                       RentStatementBuilder rentStatementBuilder,
                                       DocumentRepository documentRepository,
                                       @Qualifier("draftCaseDataObjectMapper") ObjectMapper objectMapper,
                                       CitizenPossessionClaimApplicableAnswers applicableAnswers,
                                       @Value("${claim-form.rent-statement.welsh-template-enabled:false}")
                                       boolean welshRentStatementEnabled) {
        this.pcsCaseService = pcsCaseService;
        this.payloadBuilder = payloadBuilder;
        this.documentImportService = documentImportService;
        this.claimActivityLogService = claimActivityLogService;
        this.submissionRepository = submissionRepository;
        this.rentStatementBuilder = rentStatementBuilder;
        this.documentRepository = documentRepository;
        this.objectMapper = objectMapper;
        this.applicableAnswers = applicableAnswers;
        this.welshRentStatementEnabled = welshRentStatementEnabled;
    }

    @Transactional(readOnly = true)
    public Optional<ClaimFormPayload> buildPayloadIfNotAttached(long caseReference) {
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);
        if (pcsCase.getClaims().getFirst().getClaimFormDocument() != null) {
            return Optional.empty();
        }
        return Optional.of(payloadBuilder.build(pcsCase));
    }

    /**
     * The rent statement the citizen created in the journey, rendered from the answers stored at submission.
     * Empty unless this is a citizen claim whose proof of arrears is the created statement and it has rows.
     */
    @Transactional(readOnly = true)
    public Optional<RentStatementPayload> buildRentStatementPayload(long caseReference) {
        return buildRentStatementPayload(caseReference, false);
    }

    /**
     * As {@link #buildRentStatementPayload(long)}, but {@code forceEnglish} builds the dates in English whatever the
     * claim's language, for rendering on the English template when the Welsh one cannot be rendered.
     */
    @Transactional(readOnly = true)
    public Optional<RentStatementPayload> buildRentStatementPayload(long caseReference, boolean forceEnglish) {
        PcsCaseEntity pcsCase = pcsCaseService.loadCase(caseReference);
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        if (!claim.isCitizenClaim()) {
            return Optional.empty();
        }
        return submissionRepository.findByClaimId(claim.getId())
            .map(CitizenClaimSubmissionEntity::getSubmittedClaim)
            .map(this::readClaim)
            // the case's country decides which answers apply, whatever the submitted eligibility says
            .map(submitted -> pcsCase.getLegislativeCountry() == null
                ? submitted : CitizenPossessionClaimCaseService.withCaseCountry(submitted, pcsCase))
            // only what applied at submission: no rent arrears ground means no statement
            .map(applicableAnswers::of)
            .filter(ClaimFormPersistenceService::provesArrearsWithCreatedStatement)
            .map(CitizenPossessionClaim::getRentStatement)
            .map(CitizenClaimRentStatement::getRentHistoryTable)
            .map(table -> table.stream().filter(Objects::nonNull).map(ListValue::getValue).toList())
            .flatMap(entries -> rentStatementBuilder.build(entries, useWelsh(claim) && !forceEnglish));
    }

    private static boolean provesArrearsWithCreatedStatement(CitizenPossessionClaim claim) {
        RentArrearsSection rentArrears = claim.getRentArrears();
        return rentArrears != null && rentArrears.getProofType() == RentArrearsProofType.TABLE;
    }

    /**
     * One decision for both the date language and the template: a Welsh claim (Welsh or English and Welsh, as
     * elsewhere in pcs-api) gets a Welsh statement only once the Welsh template is switched on, so until it is
     * deployed the whole statement stays English.
     */
    private boolean useWelsh(ClaimEntity claim) {
        LanguageUsed language = claim.getLanguageUsed();
        boolean welshClaim = language == LanguageUsed.WELSH || language == LanguageUsed.ENGLISH_AND_WELSH;
        return welshClaim && welshRentStatementEnabled;
    }

    private CitizenPossessionClaim readClaim(String submittedClaim) {
        try {
            return objectMapper.readValue(submittedClaim, CitizenPossessionClaim.class);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("Unable to read the submitted citizen claim", e);
        }
    }

    @Transactional
    public boolean attach(long caseReference, String dmStoreUrl) {
        return attach(caseReference, dmStoreUrl, null);
    }

    /**
     * Attaches the claim form and, when there is one, the rent statement, in one transaction so they land or
     * fail together. The statement is attached as a claim document of type RENT_STATEMENT in the same category
     * an uploaded rent statement gets, so the claim pack picks it up like an upload.
     *
     * @return false when the claim already had a claim form, so nothing was attached
     */
    @Transactional
    public boolean attach(long caseReference, String dmStoreUrl, String rentStatementDmStoreUrl) {
        ClaimEntity claim = pcsCaseService.loadCase(caseReference).getClaims().getFirst();
        if (claim.getClaimFormDocument() != null) {
            return false;
        }
        DocumentEntity document = documentImportService.addDocumentToCase(
            caseReference, dmStoreUrl, CaseFileCategory.STATEMENTS_OF_CASE);
        document.setType(DocumentType.CLAIM);
        claim.setClaimFormDocument(document);
        if (rentStatementDmStoreUrl != null) {
            DocumentEntity rentStatement = documentImportService.addDocumentToCase(
                caseReference, rentStatementDmStoreUrl, CaseFileCategory.PROPERTY_DOCUMENTS);
            rentStatement.setType(DocumentType.RENT_STATEMENT);
            rentStatement.setClaim(claim);
            // Saved first, as the submit flow saves uploads, so the claim_document key has its document id
            claim.addClaimDocuments(List.of(documentRepository.save(rentStatement)));
        }
        claimActivityLogService.logGenerationSuccess(caseReference);
        return true;
    }
}

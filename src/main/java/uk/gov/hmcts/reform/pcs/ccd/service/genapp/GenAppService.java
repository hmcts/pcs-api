package uk.gov.hmcts.reform.pcs.ccd.service.genapp;

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.io.FilenameUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.UploadedDocument;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnterGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.EnterGenAppType;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.XuiGenAppRequest;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.HelpWithFeesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.genapp.GenAppWaTaskService;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.GenAppRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentIdExtractor;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentTypeMapper;
import uk.gov.hmcts.reform.pcs.exception.GenAppException;
import uk.gov.hmcts.reform.pcs.exception.GenAppNotFoundException;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.util.YesOrNoConverter.toYesOrNo;

@Slf4j
@Service
public class GenAppService {

    private static final String GENERAL_APPLICATION_FILENAME = "General Application";

    private final GenAppRepository genAppRepository;
    private final DocumentNameService documentNameService;
    private final DocumentTypeMapper documentTypeMapper;
    private final DocumentRepository documentRepository;
    private final ClaimActivityLogService claimActivityLogService;
    private final DocumentIdExtractor documentIdExtractor;
    private final GenAppDocumentGenerator genAppDocumentGenerator;
    private final NotificationService notificationService;
    private final GenAppWaTaskService genAppWaTaskService;
    private final SystemEventExecutor systemEventExecutor;
    private final TransactionTemplate transactionTemplate;
    private final DocumentImportService documentImportService;
    private final Clock utcClock;

    public GenAppService(GenAppRepository genAppRepository,
                         DocumentNameService documentNameService,
                         DocumentTypeMapper documentTypeMapper,
                         DocumentRepository documentRepository,
                         ClaimActivityLogService claimActivityLogService,
                         DocumentIdExtractor documentIdExtractor,
                         GenAppDocumentGenerator genAppDocumentGenerator,
                         NotificationService notificationService,
                         GenAppWaTaskService genAppWaTaskService,
                         SystemEventExecutor systemEventExecutor,
                         TransactionTemplate transactionTemplate,
                         DocumentImportService documentImportService,
                         @Qualifier("utcClock") Clock utcClock) {

        this.genAppRepository = genAppRepository;
        this.documentNameService = documentNameService;
        this.documentTypeMapper = documentTypeMapper;
        this.documentRepository = documentRepository;
        this.claimActivityLogService = claimActivityLogService;
        this.documentIdExtractor = documentIdExtractor;
        this.genAppDocumentGenerator = genAppDocumentGenerator;
        this.notificationService = notificationService;
        this.genAppWaTaskService = genAppWaTaskService;
        this.systemEventExecutor = systemEventExecutor;
        this.transactionTemplate = transactionTemplate;
        this.documentImportService = documentImportService;
        this.utcClock = utcClock;
    }

    public GenAppEntity createGenAppEntity(GenAppRequest genAppRequest,
                                           PcsCaseEntity pcsCaseEntity,
                                           PartyEntity applicantParty,
                                           GenAppState initialState) {

        GenAppEntity genAppEntity = GenAppEntity.builder()
            .type(genAppRequest.getApplicationType())
            .party(applicantParty)
            .state(initialState)
            .clientReference(genAppRequest.getClientReference())
            .within14Days(genAppRequest.getWithin14Days())
            .needHwf(genAppRequest.getNeedHwf())
            .build();

        // Adding the Gen App to the PcsCaseEntity allocates it a rank,
        // which we rely on later on in this method to rename the supporting documents
        pcsCaseEntity.addGenApp(genAppEntity);

        if (genAppRequest.getNeedHwf() == VerticalYesNo.YES) {
            genAppEntity.setAppliedForHwf(genAppRequest.getAppliedForHwf());

            if (genAppRequest.getAppliedForHwf() == VerticalYesNo.YES
                && genAppRequest.getHwfReference() != null) {

                HelpWithFeesEntity helpWithFeesEntity = new HelpWithFeesEntity();
                helpWithFeesEntity.setHwfReference(genAppRequest.getHwfReference());
                genAppEntity.setHelpWithFeesEntity(helpWithFeesEntity);
            }
        }

        genAppEntity.setOtherPartiesAgreed(genAppRequest.getOtherPartiesAgreed());
        if (genAppRequest.getOtherPartiesAgreed() == VerticalYesNo.NO) {
            genAppEntity.setWithoutNotice(genAppRequest.getWithoutNotice());
            if (genAppRequest.getWithoutNotice() == VerticalYesNo.YES) {
                genAppEntity.setWithoutNoticeReason(genAppRequest.getWithoutNoticeReason());
            }
        }

        genAppEntity.setWhatOrderWanted(genAppRequest.getWhatOrderWanted());
        if (genAppRequest instanceof XuiGenAppRequest xuiGenAppRequest) {
            String draftOrderWording = DraftOrderWordingHtml.forStorage(xuiGenAppRequest.getDraftOrderWording());
            genAppEntity.setDraftOrderWording(draftOrderWording);
        }

        genAppEntity.setDocumentsUploaded(genAppRequest.getHasSupportingDocuments());
        if (genAppRequest.getHasSupportingDocuments() == VerticalYesNo.YES) {
            List<DocumentEntity> documentEntities
                = createDocumentEntities(genAppRequest.getUploadedDocuments(),
                                         pcsCaseEntity,
                                         genAppEntity,
                                         applicantParty.getId());

            genAppEntity.setDocuments(documentEntities);
        }

        genAppEntity.setLanguageUsed(genAppRequest.getLanguageUsed());
        genAppEntity.setApplicationSubmittedDate(LocalDateTime.now(utcClock));

        if (genAppRequest.getSotAccepted() != VerticalYesNo.YES) {
            throw new GenAppException("Statement of truth must be accepted to create a gen app");
        }

        StatementOfTruthEntity statementOfTruthEntity = StatementOfTruthEntity.builder()
            .accepted(toYesOrNo(genAppRequest.getSotAccepted()))
            .fullName(genAppRequest.getSotFullName())
            .firmName(genAppRequest.getSotFirmName())
            .positionHeld(genAppRequest.getSotPositionHeld())
            .completedDate(LocalDateTime.now(utcClock))
            .build();
        genAppEntity.setStatementOfTruth(statementOfTruthEntity);

        return genAppRepository.save(genAppEntity);
    }

    public void createGenAppEntity(PCSCase caseData,
                                   PcsCaseEntity pcsCaseEntity,
                                   PartyEntity applicantParty,
                                   GenAppState initialState) {

        EnterGenAppRequest enterGenAppRequest = caseData.getEnterGenAppRequest();
        boolean isSuspendApplication = enterGenAppRequest.getApplicationTypeOption() == EnterGenAppType.SUSPEND;

        GenAppEntity genAppEntity = GenAppEntity.builder()
            .type(enterGenAppRequest.getApplicationTypeOption().getStandardGenAppType())
            .party(applicantParty)
            .applicationReceivedDate(enterGenAppRequest.getDateReceived())
            .applicationSubmittedDate(LocalDateTime.now(utcClock))
            .within14Days(enterGenAppRequest.getWithin14Days())
            .state(initialState)
            .feeAmountReceived(enterGenAppRequest.getFeeAmountReceived())
            .appliedForHwf(enterGenAppRequest.getAppliedForHwf())
            .otherPartiesAgreed(isSuspendApplication ? null : enterGenAppRequest.getAllPartiesAgree())
            .build();

        if (enterGenAppRequest.getApplicationTypeOption() == EnterGenAppType.SOMETHING_ELSE) {
            genAppEntity.setSomethingElseDetails(enterGenAppRequest.getSomethingElseDetails());
        }

        // Adding the Gen App to the PcsCaseEntity allocates it a rank,
        // which we rely on later on in this method to rename the supporting documents
        pcsCaseEntity.addGenApp(genAppEntity);

        if (enterGenAppRequest.getAppliedForHwf() == VerticalYesNo.YES) {
            HelpWithFeesEntity helpWithFeesEntity = new HelpWithFeesEntity();
            helpWithFeesEntity.setHwfReference(enterGenAppRequest.getHwfReference());
            genAppEntity.setHelpWithFeesEntity(helpWithFeesEntity);
        }

        if (!isSuspendApplication && enterGenAppRequest.getAllPartiesAgree() == VerticalYesNo.NO) {
            genAppEntity.setWithoutNotice(enterGenAppRequest.getWithoutNotice());
        }

        Document uploadedGenApp = caseData.getUploadSingleDocument();
        DocumentEntity submissionDocument = createSubmissionDocumentEntity(
            uploadedGenApp, pcsCaseEntity, genAppEntity, applicantParty.getId()
        );
        genAppEntity.setSubmissionDocument(submissionDocument);

        List<DocumentEntity> additionalEvidenceDocuments = createRelatedEvidenceDocumentEntities(
            enterGenAppRequest.getRelatedEvidence(), pcsCaseEntity, genAppEntity, applicantParty.getId()
        );
        genAppEntity.setDocuments(additionalEvidenceDocuments);

        genAppRepository.save(genAppEntity);
        if (submissionDocument != null) {
            claimActivityLogService.logGenerationSuccess(pcsCaseEntity, applicantParty);
        }
    }

    public GenAppEntity loadGenApp(UUID genAppId) {
        return genAppRepository.findById(genAppId)
            .orElseThrow(() -> new GenAppNotFoundException("No gen app found with ID " + genAppId));
    }

    public void generateSubmissionDocument(UUID genAppId) {
        Long caseReference = genAppRepository.findCaseReferenceById(genAppId);
        if (caseReference == null) {
            throw new GenAppNotFoundException("No gen app found with ID " + genAppId);
        }
        String documentUrl = transactionTemplate.execute(status -> renderSubmissionDocument(genAppId));
        if (documentUrl == null) {
            return;
        }
        try {
            systemEventExecutor.execute(caseReference, UUID.randomUUID(), context -> {
                attachSubmissionDocument(genAppId, documentUrl, context.currentState());
                return SystemEventResult.withoutStateTransition("genAppDocumentGenerated",
                    "Application form generated");
            });
        } catch (Exception e) {
            deleteOrphanedDocument(genAppId, documentUrl);
            throw e;
        }
    }

    private String renderSubmissionDocument(UUID genAppId) {
        GenAppEntity genAppEntity = loadGenApp(genAppId);

        if (genAppEntity.getSubmissionDocument() != null) {
            return null;
        }

        return genAppDocumentGenerator.renderSubmissionDocument(
            genAppEntity.getPcsCase().getCaseReference(), genAppEntity, genAppEntity.getParty());
    }

    private void attachSubmissionDocument(UUID genAppId, String documentUrl, String caseState) {
        GenAppEntity genAppEntity = loadGenApp(genAppId);

        if (genAppEntity.getSubmissionDocument() != null) {
            return;
        }

        long caseReference = genAppEntity.getPcsCase().getCaseReference();
        genAppDocumentGenerator.attachSubmissionDocument(caseReference, genAppEntity, documentUrl);
        notificationService.sendGenAppReceivedEmail(genAppEntity);
        if (!State.PENDING_CASE_ISSUED.name().equals(caseState)) {
            genAppWaTaskService.createReviewGenAppTask(caseReference, genAppEntity);
            genAppWaTaskService.createTranslationTaskForGenApp(genAppEntity);
        }
    }

    private void deleteOrphanedDocument(UUID genAppId, String documentUrl) {
        try {
            documentImportService.deleteDocument(documentUrl);
        } catch (Exception e) {
            log.error("Failed to delete orphaned gen app document for gen app {}: {}", genAppId, documentUrl, e);
        }
    }

    private DocumentEntity createSubmissionDocumentEntity(Document document,
                                                          PcsCaseEntity pcsCaseEntity,
                                                          GenAppEntity genAppEntity,
                                                          UUID applicantPartyId) {

        if (document == null) {
            return null;
        }

        ClaimEntity mainClaimEntity = pcsCaseEntity.getClaims().getFirst();
        String extension = FilenameUtils.getExtension(document.getFilename());
        String newFileName = GENERAL_APPLICATION_FILENAME + "." + extension;
        String renamedFilename = documentNameService
            .appendGenAppPostfix(newFileName, genAppEntity, mainClaimEntity, applicantPartyId);

        DocumentEntity documentEntity = buildDocumentEntity(document, pcsCaseEntity, genAppEntity, renamedFilename,
            CaseFileCategory.APPLICATIONS.getId(), DocumentType.GENERAL_APPLICATION);

        return documentRepository.save(documentEntity);
    }

    private List<DocumentEntity> createRelatedEvidenceDocumentEntities(
        List<ListValue<Document>> relatedEvidenceDocuments, PcsCaseEntity pcsCaseEntity, GenAppEntity genAppEntity,
        UUID applicantPartyId) {

        if (relatedEvidenceDocuments == null) {
            return List.of();
        }

        ClaimEntity mainClaimEntity = pcsCaseEntity.getClaims().getFirst();

        List<DocumentEntity> documentEntities = relatedEvidenceDocuments.stream()
            .map(ListValue::getValue)
            .map(document -> {
                String renamedFilename = documentNameService
                    .appendGenAppPostfix(document.getFilename(), genAppEntity, mainClaimEntity, applicantPartyId);

                return buildDocumentEntity(document, pcsCaseEntity, genAppEntity, renamedFilename,
                    CaseFileCategory.UNCATEGORISED_DOCUMENTS.getId(), null);
            })
            .toList();

        return documentRepository.saveAll(documentEntities);
    }

    private List<DocumentEntity> createDocumentEntities(List<ListValue<UploadedDocument>> uploadedDocuments,
                                                        PcsCaseEntity pcsCaseEntity,
                                                        GenAppEntity genAppEntity,
                                                        UUID applicantPartyId) {

        if (uploadedDocuments == null) {
            return List.of();
        }

        ClaimEntity mainClaimEntity = pcsCaseEntity.getClaims().getFirst();

        List<DocumentEntity> documentEntities = uploadedDocuments.stream()
            .map(ListValue::getValue)
            .map(uploadedDocument -> {
                String originalFilename = uploadedDocument.getDocument().getFilename();
                String updatedFilename = documentNameService
                    .appendGenAppPostfix(originalFilename, genAppEntity, mainClaimEntity, applicantPartyId);

                DocumentType type = uploadedDocument.getDocumentType() != null
                    ? documentTypeMapper.mapToDocumentType(uploadedDocument.getDocumentType())
                    : null;

                DocumentEntity documentEntity = buildDocumentEntity(uploadedDocument.getDocument(), pcsCaseEntity,
                    genAppEntity, updatedFilename, CaseFileCategory.APPLICATIONS.getId(), type);
                documentEntity.setContentType(uploadedDocument.getContentType());
                documentEntity.setSize(uploadedDocument.getSizeInBytes());

                return documentEntity;
            })
            .toList();

        return documentRepository.saveAll(documentEntities);
    }

    private DocumentEntity buildDocumentEntity(Document document, PcsCaseEntity pcsCaseEntity,
                                               GenAppEntity genAppEntity, String fileName, String categoryId,
                                               DocumentType type) {
        return DocumentEntity.builder()
            .pcsCase(pcsCaseEntity)
            .generalApplication(genAppEntity)
            .url(document.getUrl())
            .documentId(documentIdExtractor.extractDocumentId(document.getUrl()))
            .fileName(fileName)
            .binaryUrl(document.getBinaryUrl())
            .categoryId(categoryId)
            .type(type)
            .build();
    }

}

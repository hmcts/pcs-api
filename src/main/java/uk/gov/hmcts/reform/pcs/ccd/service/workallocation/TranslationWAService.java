package uk.gov.hmcts.reform.pcs.ccd.service.workallocation;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.PackSkipRules;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentTranslationService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormDocumentGenerator.expectedClaimFormFilename;
import static uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormDocumentGenerator.counterClaimFormFilename;
import static uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormPersistenceService.defendantNumber;
import static uk.gov.hmcts.reform.pcs.ccd.service.defenceform.DefenceFormDocumentGenerator.expectedDefenceFormFilename;
import static uk.gov.hmcts.reform.pcs.ccd.service.defenceform.DefenceFormPersistenceService.defendantNumber;
import static uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService.GENERATED_DOC_EXTENSION;

@Service
@RequiredArgsConstructor
public class TranslationWAService {

    private final CamundaService camundaService;
    private final TaskDescriptionService taskDescriptionService;
    private final PartyService partyService;
    private final DocumentNameService documentNameService;
    private final FeatureToggleService featureToggleService;
    private final DocumentTranslationService documentTranslationService;
    private final PackSkipRules packSkipRules;

    /**
     * Records each of a party's submitted documents as needing translation into English, with a task each, rather than
     * a task listing them. A form is recorded once it is generated, so only the case's own documents count here.
     */
    private boolean requestedEach(List<DocumentEntity> documents, LanguageUsed from, LanguageUsed to) {
        if (!featureToggleService.isEnabled(FeatureFlag.TRANSLATION_REQUESTS)) {
            return false;
        }
        documents.stream()
            .filter(document -> document.getId() != null)
            .forEach(document -> documentTranslationService.request(document, from, to));
        return true;
    }

    /**
     * Records a generated form as needing translation: into English if its party wrote in Welsh, and into Welsh if
     * another party on the case asked for Welsh. Before translation requests, the submission's task named the form by
     * the name it would be generated with.
     */
    public void requestForGeneratedForm(DocumentEntity form, PartyEntity party, LanguageUsed languageUsed) {
        if (!featureToggleService.isEnabled(FeatureFlag.TRANSLATION_REQUESTS)) {
            return;
        }
        if (isTranslationRequired(languageUsed)) {
            documentTranslationService.request(form, languageUsed, LanguageUsed.ENGLISH);
        }
        if (languageUsed != LanguageUsed.WELSH && packSkipRules.othersWantWelsh(form.getPcsCase(), party)) {
            documentTranslationService.request(form, LanguageUsed.ENGLISH, LanguageUsed.WELSH);
        }
    }

    public void createTranslateDefendantSubmittedDocumentTask(PcsCaseEntity pcsCaseEntity, PartyEntity party,
                                                      List<DocumentEntity> documents) {
        if (documents.isEmpty() || requestedEach(documents, LanguageUsed.WELSH, LanguageUsed.ENGLISH)) {
            return;
        }

        long caseReference = pcsCaseEntity.getCaseReference();
        ClaimEntity mainClaim = pcsCaseEntity.getClaims().getFirst();

        String description = taskDescriptionService.createTranslateDefendantDocumentDescription(
            caseReference, mainClaim, party, documents);

        camundaService.createTask(caseReference, TaskType.TRANSLATE_DEFENDANT_SUBMITTED_DOCUMENT, description);
    }

    public void createTranslateClaimantSubmittedDocumentTask(PcsCaseEntity pcsCaseEntity, PartyEntity party,
                                                     List<DocumentEntity> documents) {
        if (documents.isEmpty() || requestedEach(documents, LanguageUsed.WELSH, LanguageUsed.ENGLISH)) {
            return;
        }

        long caseReference = pcsCaseEntity.getCaseReference();
        ClaimEntity mainClaim = pcsCaseEntity.getClaims().getFirst();

        String description = taskDescriptionService.createTranslateClaimantDocumentDescription(
            caseReference, mainClaim, party, documents);

        camundaService.createTask(caseReference, TaskType.TRANSLATE_CLAIMANT_SUBMITTED_DOCUMENT, description);
    }

    public boolean isTranslationRequired(LanguageUsed languageUsed) {
        return languageUsed == LanguageUsed.WELSH || languageUsed == LanguageUsed.ENGLISH_AND_WELSH;
    }

    public void triggerTranslationTasksForFlaggingParty(PartyEntity flaggingParty) {
        triggerDefendantDocumentTranslationTask(flaggingParty);
        triggerClaimantDocumentTranslationTask(flaggingParty);
    }

    private void triggerClaimantDocumentTranslationTask(PartyEntity flaggingParty) {
        PcsCaseEntity pcsCaseEntity = flaggingParty.getPcsCase();
        ClaimEntity mainClaim = pcsCaseEntity.getClaims().getFirst();

        for (PartyEntity party : pcsCaseEntity.getParties()) {
            boolean isOtherClaimant = !party.getId().equals(flaggingParty.getId())
                && partyService.getPartyRole(party) == PartyRole.CLAIMANT;

            if (isOtherClaimant) {
                List<DocumentEntity> documents = new ArrayList<>();
                if (party.isClaimCreator()) {
                    documents.add(resolveGeneratedClaimForm());
                    documents.addAll(pcsCaseEntity.getDocuments().stream()
                        .filter(document -> document.getClaim() != null
                            && document.getClaim().getId().equals(mainClaim.getId()))
                        .toList());
                }
                documents.addAll(resolveGeneratedGenAppDocuments(pcsCaseEntity, party, mainClaim));

                documents.addAll(pcsCaseEntity.getDocuments().stream()
                    .filter(document -> isPartyDocument(document, party))
                    .toList());

                if (!requestedEach(withGeneratedForms(documents, party), LanguageUsed.ENGLISH, LanguageUsed.WELSH)) {
                    createTranslateClaimantSubmittedDocumentTask(pcsCaseEntity, party, documents);
                }
            }
        }
    }

    private void triggerDefendantDocumentTranslationTask(PartyEntity flaggingParty) {
        PcsCaseEntity pcsCaseEntity = flaggingParty.getPcsCase();
        ClaimEntity mainClaim = pcsCaseEntity.getClaims().getFirst();

        for (PartyEntity party : pcsCaseEntity.getParties()) {
            boolean isOtherDefendant = !party.getId().equals(flaggingParty.getId())
                && partyService.getPartyRole(party) == PartyRole.DEFENDANT;

            if (isOtherDefendant) {
                List<DocumentEntity> documents = new ArrayList<>();
                resolveGeneratedDefenceForm(pcsCaseEntity, party).ifPresent(documents::add);
                resolveGeneratedCounterClaimForm(pcsCaseEntity, party).ifPresent(documents::add);
                documents.addAll(resolveGeneratedGenAppDocuments(pcsCaseEntity, party, mainClaim));

                documents.addAll(pcsCaseEntity.getDocuments().stream()
                    .filter(document -> isPartyDocument(document, party))
                    .toList());

                if (!requestedEach(withGeneratedForms(documents, party), LanguageUsed.ENGLISH, LanguageUsed.WELSH)) {
                    createTranslateDefendantSubmittedDocumentTask(pcsCaseEntity, party, documents);
                }
            }
        }
    }

    /**
     * The party's documents with their generated forms in place of the names they would be generated with. A form
     * still to be generated is recorded when it is, as another party wants Welsh.
     */
    private static List<DocumentEntity> withGeneratedForms(List<DocumentEntity> documents, PartyEntity party) {
        PcsCaseEntity pcsCase = party.getPcsCase();
        List<DocumentEntity> forms = new ArrayList<>();
        if (party.isClaimCreator() && !pcsCase.getClaims().isEmpty()) {
            forms.add(pcsCase.getClaims().getFirst().getClaimFormDocument());
        }
        pcsCase.getDefendantResponses().stream()
            .filter(response -> response.getParty() != null && response.getParty().getId().equals(party.getId()))
            .forEach(response -> forms.add(response.getSubmissionDocument()));
        pcsCase.getGenApps().stream()
            .filter(genApp -> genApp.getParty() != null && genApp.getParty().getId().equals(party.getId()))
            .forEach(genApp -> forms.add(genApp.getSubmissionDocument()));
        pcsCase.getDocuments().stream()
            .filter(document -> document.getType() == DocumentType.COUNTERCLAIM && document.getCounterClaim() != null
                && document.getParty() != null && document.getParty().getId().equals(party.getId()))
            .forEach(forms::add);
        return Stream.concat(forms.stream().filter(Objects::nonNull),
            documents.stream().filter(document -> document.getId() != null)).distinct().toList();
    }

    private DocumentEntity resolveGeneratedClaimForm() {
        return DocumentEntity.builder().fileName(expectedClaimFormFilename() + GENERATED_DOC_EXTENSION).build();
    }

    private Optional<DocumentEntity> resolveGeneratedDefenceForm(PcsCaseEntity pcsCaseEntity, PartyEntity party) {
        return pcsCaseEntity.getDefendantResponses().stream()
            .filter(response -> response.getParty() != null
                && response.getParty().getId().equals(party.getId()))
            .findFirst()
            .map(response -> DocumentEntity.builder()
                .fileName(expectedDefenceFormFilename(defendantNumber(response)) + GENERATED_DOC_EXTENSION)
                .build());
    }

    private Optional<DocumentEntity> resolveGeneratedCounterClaimForm(PcsCaseEntity pcsCaseEntity,
                                                                       PartyEntity party) {
        return pcsCaseEntity.getCounterClaims().stream()
            .filter(counterClaim -> counterClaim.getParty() != null
                && counterClaim.getParty().getId().equals(party.getId()))
            .findFirst()
            .map(counterClaim -> DocumentEntity.builder()
                .fileName(counterClaimFormFilename(
                    featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4),
                    counterClaim.getRank(),
                    defendantNumber(counterClaim)
                ) + GENERATED_DOC_EXTENSION)
                .build());
    }

    private List<DocumentEntity> resolveGeneratedGenAppDocuments(PcsCaseEntity pcsCaseEntity, PartyEntity party,
                                                                   ClaimEntity mainClaim) {
        return pcsCaseEntity.getGenApps().stream()
            .filter(genApp -> genApp.getParty() != null && genApp.getParty().getId().equals(party.getId()))
            .map(genApp -> DocumentEntity.builder()
                .fileName(documentNameService.expectedGenAppFilename(genApp, mainClaim) + GENERATED_DOC_EXTENSION)
                .build())
            .toList();
    }

    private boolean isPartyDocument(DocumentEntity document, PartyEntity partyEntity) {
        if (document.getType() == DocumentType.DEFENDANT_ACCESS_CODE
            || document.getType() == DocumentType.COUNTERCLAIM) {
            return false;
        }

        GenAppEntity generalApplication = document.getGeneralApplication();
        if (generalApplication != null && document.equals(generalApplication.getSubmissionDocument())) {
            return false;
        }

        PartyEntity documentParty = resolveOwningParty(document);
        return documentParty != null && documentParty.getId().equals(partyEntity.getId());
    }

    private PartyEntity resolveOwningParty(DocumentEntity document) {
        if (document.getParty() != null) {
            return document.getParty();
        }
        if (document.getCounterClaim() != null) {
            return document.getCounterClaim().getParty();
        }
        if (document.getGeneralApplication() != null) {
            return document.getGeneralApplication().getParty();
        }
        return null;
    }

}

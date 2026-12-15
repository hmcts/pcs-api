package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.ObjectUtils;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.OrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoles;
import uk.gov.hmcts.reform.pcs.ccd.service.UserRoleService;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.EnforcementDocumentVisibilityService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppVisibilityService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Component
@RequiredArgsConstructor
public class DocumentsView {

    private final UserRoleService userRoleService;
    private final GenAppVisibilityService genAppVisibilityService;
    private final EnforcementDocumentVisibilityService enforcementDocumentVisibilityService;
    private final UploadTimestampProvider uploadTimestampProvider;
    private final SecurityContextService securityContextService;
    private final OrderRepository orderRepository;
    private final FeatureToggleService featureToggleService;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity, String organisationId) {
        // CDAM only serves a document attached to a case to a user who can see it in the case. Bulk print and
        // bundling download documents as PCS's IDAM system account, so it sees what they send: access code letters
        // and what an internal user sees in case file view. It cannot read allDocuments, so that is not built.
        if (securityContextService.isIdamSystemUser()) {
            pcsCase.setSystemDocuments(pcsCaseEntity.getDocuments().stream()
                .filter(document -> document.getType() == DocumentType.DEFENDANT_ACCESS_CODE
                    || isVisibleToInternalReaders(document))
                .map(this::toListValue)
                .toList());
        } else {
            pcsCase.setAllDocuments(mapAndWrapDocuments(pcsCaseEntity, organisationId));
        }
    }

    /** What an internal user sees in case file view. The case bundle holds the same documents. */
    public static boolean isVisibleToInternalReaders(DocumentEntity document) {
        if (DocumentType.isPostalRecord(document.getType())) {
            return false;
        }
        GenAppEntity genApp = document.getGeneralApplication();
        CounterClaimEntity counterClaim = document.getCounterClaim();
        return (genApp == null || isVisibleToInternalReaders(genApp))
            && (counterClaim == null || isVisibleToInternalReaders(counterClaim));
    }

    public static boolean isVisibleToInternalReaders(GenAppEntity genApp) {
        return GenAppVisibilityService.isGenAppDocumentVisibleToInternalUsers(genApp);
    }

    /** Every user sees an issued counterclaim's documents, and none sees an unissued one's. */
    public static boolean isVisibleToInternalReaders(CounterClaimEntity counterClaim) {
        return counterClaim.getStatus() == CounterClaimState.COUNTER_CLAIM_ISSUED;
    }

    private List<ListValue<Document>> mapAndWrapDocuments(PcsCaseEntity pcsCaseEntity, String organisationId) {

        if (pcsCaseEntity.getDocuments().isEmpty()) {
            return List.of();
        }

        UserRoles userRoles =
            userRoleService.getCurrentUserCaseRoles(pcsCaseEntity.getCaseReference());
        // Court staff and judges see every without-notice order, so only a party's view looks up who each was served
        // on, for all of them at once.
        Map<UUID, List<PartyEntity>> recipients = GenAppVisibilityService.isInternalUser(userRoles.roles())
            ? Map.of()
            : orderRepository.findServedPartiesByDocumentIds(pcsCaseEntity.getDocuments().stream()
                .filter(document -> document.getType() == DocumentType.WITHOUT_NOTICE_ORDER)
                .map(DocumentEntity::getId)
                .toList());

        // Posted evidence is a record of what was printed; court staff granted the flag see it, to check the print.
        boolean showPostedEvidence = GenAppVisibilityService.isInternalUser(userRoles.roles())
            && pcsCaseEntity.getDocuments().stream()
            .anyMatch(document -> document.getType() == DocumentType.POSTED_EVIDENCE)
            && featureToggleService.isEnabled(FeatureFlag.POSTED_EVIDENCE_CASE_FILE_VIEW);

        return pcsCaseEntity.getDocuments().stream()
            .filter(documentEntity -> showPostedEvidence && documentEntity.getType() == DocumentType.POSTED_EVIDENCE
                || this.isDocumentVisibleToUser(documentEntity, pcsCaseEntity, userRoles, organisationId, recipients))
            .map(this::toListValue)
            .collect(Collectors.toList());
    }

    private ListValue<Document> toListValue(DocumentEntity entity) {
        return ListValue.<Document>builder()
            .id(entity.getId().toString())
            .value(Document.builder()
                       .filename(entity.getFileName())
                       .url(entity.getUrl())
                       .binaryUrl(entity.getBinaryUrl())
                       .categoryId(categoryId(entity))
                       .uploadTimestamp(uploadTimestampProvider.uploadTimestamp(entity))
                       .build())
            .build();
    }

    // Case file view shows every folder to every user, so posted evidence goes in an existing one: a folder of its
    // own would show, empty, to users not granted the flag.
    private static String categoryId(DocumentEntity entity) {
        return entity.getType() == DocumentType.POSTED_EVIDENCE
            ? CaseFileCategory.CORRESPONDENCE.getId()
            : entity.getCategoryId();
    }

    private boolean isDocumentVisibleToUser(DocumentEntity documentEntity, PcsCaseEntity pcsCaseEntity,
                                            UserRoles userRoles, String organisationId,
                                            Map<UUID, List<PartyEntity>> recipients) {
        // Access code letters are only for bulk print, which finds them in systemDocuments; posted evidence is
        // only a record of what was printed.
        if (DocumentType.isPostalRecord(documentEntity.getType())) {
            return false;
        }

        if (enforcementDocumentVisibilityService.isEnforcementDocument(documentEntity.getType())) {
            return enforcementDocumentVisibilityService.isVisibleToUser(userRoles.roles(), pcsCaseEntity,
                                                                        organisationId);
        }

        GenAppEntity genAppEntity = documentEntity.getGeneralApplication();

        if (genAppEntity != null) {
            return genAppVisibilityService.isGenAppDocumentVisibleToUser(
                genAppEntity,
                userRoles.userId(),
                organisationId,
                userRoles.roles()
            );
        }

        if (documentEntity.getType() == DocumentType.WITHOUT_NOTICE_ORDER) {
            // Generated orders use their recorded recipients; uploads retain the selected party's access rules.
            // Enforce this even when making new orders is disabled.
            List<PartyEntity> servedOn = recipients.getOrDefault(documentEntity.getId(), List.of());
            return (servedOn.isEmpty() ? Collections.singletonList(documentEntity.getParty()) : servedOn).stream()
                .anyMatch(party -> genAppVisibilityService
                    .isWithoutNoticeVisibleToUser(party, userRoles.userId(), organisationId, userRoles.roles()));
        }

        if (isHearingNotice(documentEntity)) {
            // Each recipient's copy is theirs alone. A hearing can move between without-notice and on-notice
            // listings, so a notice never becomes visible to a party it was not served on.
            return genAppVisibilityService.isWithoutNoticeVisibleToUser(documentEntity.getParty(),
                userRoles.userId(), organisationId, userRoles.roles());
        }

        CounterClaimEntity counterClaim = documentEntity.getCounterClaim();
        if (counterClaim != null) {
            return isVisibleToInternalReaders(counterClaim);
        }

        return true;
    }

    private static boolean isHearingNotice(DocumentEntity document) {
        return document.getType() == DocumentType.HEARING_CHANGE_NOTICE
            || document.getType() == DocumentType.NOTICE_OF_HEARING && document.getParty() != null;
    }

    public static boolean isDescriptionEmpty(DocumentEntity documentEntity) {
        return ObjectUtils.isEmpty(documentEntity.getDescription())
                || documentEntity.getDescription().trim().isEmpty();
    }

    public static boolean isNotGenAppDocument(DocumentEntity documentEntity) {
        return documentEntity.getGeneralApplication() == null;
    }

}

package uk.gov.hmcts.reform.pcs.ccd.event.citizen;

import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.DecentralisedConfigBuilder;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.DocumentUploadCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.DocumentUploadDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.documentupload.RelatedApplicationOption;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppType;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.EventStates;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim.CitizenClaimantEventAccess;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppVisibilityService;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.service.respondpossessionclaim.CounterClaimVisibilityService;
import uk.gov.hmcts.reform.pcs.exception.CaseAccessException;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.event.EventId.uploadDocuments;

@Slf4j
@Component
@AllArgsConstructor
public class UploadDocuments implements CCDConfig<PCSCase, State, UserRole> {

    private final PcsCaseService pcsCaseService;
    private final PartyService partyService;
    private final OrganisationService organisationService;
    private final SecurityContextService securityContextService;
    private final DocumentService documentService;
    private final GenAppVisibilityService genAppVisibilityService;
    private final CounterClaimVisibilityService counterClaimVisibilityService;
    private final CitizenClaimantEventAccess citizenClaimantEventAccess;

    @Override
    public void configureDecentralised(DecentralisedConfigBuilder<PCSCase, State, UserRole> configBuilder) {
        configBuilder
            .decentralisedEvent(uploadDocuments.name(), this::submit, this::start)
            .forStates(EventStates.uploadDocuments())
            .name("Upload additional documents")
            .showCondition(ShowConditions.NEVER_SHOW)
            .grant(Permission.CRU, UserRole.DEFENDANT)
            .grant(Permission.CRU, UserRole.GA_DEFENDANT_SOLICITOR)
            // For the citizen claimant: see CitizenClaimantEventAccess for who else holds [CREATOR]
            .grant(Permission.CRU, UserRole.CREATOR);
    }

    private PCSCase start(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase caseData = eventPayload.caseData();

        if (caseData.getDocumentUploadDetails() == null) {
            caseData.setDocumentUploadDetails(new DocumentUploadDetails());
        }

        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        String currentUserId = securityContextService.getCurrentUserId();
        String organisationId = organisationService.getOrganisationIdForCurrentUser();
        citizenClaimantEventAccess.refusal(pcsCaseEntity, organisationId).ifPresent(error -> {
            throw new CaseAccessException(error);
        });

        List<ListValue<RelatedApplicationOption>> options = new ArrayList<>(
            visibleGenAppsForUser(pcsCaseEntity, currentUserId, organisationId).stream()
                .map(this::toOption)
                .filter(Objects::nonNull)
                .toList());

        visibleCounterClaimForUser(pcsCaseEntity, currentUserId)
            .map(this::toCounterClaimOption)
            .ifPresent(options::add);

        caseData.getDocumentUploadDetails().setRelatedApplicationOptions(options);

        caseData.getDocumentUploadDetails().setShowRelatedApplicationsPage(
            options.isEmpty() ? YesOrNo.NO : YesOrNo.YES);

        return caseData;
    }

    private List<GenAppEntity> visibleGenAppsForUser(PcsCaseEntity pcsCaseEntity,
                                                     String currentUserId,
                                                     String organisationId) {

        return genAppVisibilityService.getVisibleGenAppsToUser(
            pcsCaseEntity.getGenApps(),
            currentUserId,
            organisationId
        );
    }

    private Optional<CounterClaimEntity> visibleCounterClaimForUser(PcsCaseEntity pcsCaseEntity, String currentUserId) {
        return counterClaimVisibilityService.getVisibleCounterClaimForUser(
            pcsCaseEntity.getCounterClaims(), currentUserId);
    }

    private ListValue<RelatedApplicationOption> toOption(GenAppEntity genApp) {
        DocumentUploadCategory category = mapGenAppTypeToCategory(genApp.getType());
        if (category == null) {
            return null;
        }
        RelatedApplicationOption option = RelatedApplicationOption.builder()
            .genAppId(genApp.getId().toString())
            .category(category)
            .submittedDate(genApp.getApplicationSubmittedDate())
            .build();
        return ListValue.<RelatedApplicationOption>builder()
            .id(genApp.getId().toString())
            .value(option)
            .build();
    }

    private ListValue<RelatedApplicationOption> toCounterClaimOption(CounterClaimEntity counterClaim) {
        RelatedApplicationOption option = RelatedApplicationOption.builder()
            .counterClaimId(counterClaim.getId().toString())
            .category(DocumentUploadCategory.COUNTERCLAIM)
            .submittedDate(counterClaim.getClaimSubmittedDate())
            .build();
        return ListValue.<RelatedApplicationOption>builder()
            .id(counterClaim.getId().toString())
            .value(option)
            .build();
    }

    private DocumentUploadCategory mapGenAppTypeToCategory(GenAppType type) {
        if (type == null) {
            return null;
        }
        return switch (type) {
            case ADJOURN -> DocumentUploadCategory.ADJOURN_HEARING_APPLICATION;
            case SUSPEND -> DocumentUploadCategory.SUSPEND_EVICTION_APPLICATION;
            case SET_ASIDE -> DocumentUploadCategory.SET_ASIDE_ORDER_APPLICATION;
            case SOMETHING_ELSE -> DocumentUploadCategory.GENERAL_APPLICATION;
        };
    }

    private SubmitResponse<State> submit(EventPayload<PCSCase, State> eventPayload) {
        long caseReference = eventPayload.caseReference();
        PCSCase caseData = eventPayload.caseData();

        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        String currentUserId = securityContextService.getCurrentUserId();
        String organisationId = organisationService.getOrganisationIdForCurrentUser();
        Optional<String> refusal = citizenClaimantEventAccess.refusal(pcsCaseEntity, organisationId);
        if (refusal.isPresent()) {
            return SubmitResponse.<State>builder().errors(List.of(refusal.get())).build();
        }

        PartyEntity uploadingParty = partyService.getPartyEntityByIdamId(currentUserId, caseReference);

        UUID selectedId = parseSelectedRelatedApplicationId(caseData);
        GenAppEntity selectedGenApp =
            resolveSelectedGenApp(selectedId, pcsCaseEntity, currentUserId, organisationId);
        CounterClaimEntity selectedCounterClaim = selectedGenApp == null
            ? resolveSelectedCounterClaim(selectedId, pcsCaseEntity, currentUserId)
            : null;

        documentService.linkAdditionalDocumentsToCase(
            caseData.getUploadedAdditionalDocuments(),
            pcsCaseEntity,
            uploadingParty,
            selectedGenApp,
            selectedCounterClaim
        );

        return SubmitResponse.<State>builder().build();
    }

    private UUID parseSelectedRelatedApplicationId(PCSCase caseData) {
        DocumentUploadDetails details = caseData.getDocumentUploadDetails();
        if (details == null || details.getSelectedRelatedApplicationId() == null) {
            return null;
        }
        try {
            return UUID.fromString(details.getSelectedRelatedApplicationId());
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    private GenAppEntity resolveSelectedGenApp(UUID selectedId, PcsCaseEntity pcsCaseEntity,
                                               String currentUserId, String organisationId) {
        if (selectedId == null) {
            return null;
        }
        return visibleGenAppsForUser(pcsCaseEntity, currentUserId, organisationId).stream()
            .filter(genApp -> selectedId.equals(genApp.getId()))
            .findFirst()
            .orElse(null);
    }

    private CounterClaimEntity resolveSelectedCounterClaim(UUID selectedId, PcsCaseEntity pcsCaseEntity,
                                                           String currentUserId) {
        if (selectedId == null) {
            return null;
        }
        return visibleCounterClaimForUser(pcsCaseEntity, currentUserId)
            .filter(counterClaim -> selectedId.equals(counterClaim.getId()))
            .orElse(null);
    }
}

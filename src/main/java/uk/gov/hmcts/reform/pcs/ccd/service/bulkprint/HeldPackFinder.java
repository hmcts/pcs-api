package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.genapp.GenAppState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.DefendantResponseStatus;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.GenAppEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormDocumentGenerator.counterClaimFormFilename;
import static uk.gov.hmcts.reform.pcs.ccd.service.counterclaimform.CounterClaimFormPersistenceService.defendantNumber;
import static uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentNameService.GENERATED_DOC_EXTENSION;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;

/**
 * Finds what the bulk print sweep is holding back, for court staff to release with the Release Pack event.
 * It asks {@link PackSkipRules}, so the list matches what the sweep holds: the claim form while the claim pack is
 * held, each submitted defence form and issued counterclaim while the defence pack is held, and each gen app the
 * gen-app sweep would post that is held for translation. Two more are listed though the sweep never holds them:
 * issued without-notice gen apps, whose notifications are withheld by the nature of the application, and pending
 * counterclaims with a Help with Fees reference, which wait for court staff to check the Help with Fees covers the
 * fee. A document already posted to anyone is not held. They are listed as Case File View shows documents: by
 * category, then by date.
 */
@Service
@RequiredArgsConstructor
public class HeldPackFinder {

    private static final Comparator<HeldPack> CASE_FILE_VIEW_ORDER = Comparator
        .comparingInt(HeldPackFinder::categoryOrder)
        .thenComparing(HeldPackFinder::submittedDate, Comparator.nullsLast(Comparator.naturalOrder()))
        .thenComparing(HeldPack::label, Comparator.nullsLast(Comparator.naturalOrder()));

    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final SentPackDocuments sentPackDocuments;
    private final PackSkipRules packSkipRules;
    private final GenAppPackSelector genAppPackSelector;
    private final FeatureToggleService featureToggleService;

    public List<HeldPack> findHeldPacks(PcsCaseEntity pcsCase) {
        if (pcsCase.getClaims().isEmpty()) {
            return List.of();
        }
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        if (claim.getClaimIssuedDate() == null) {
            return List.of();
        }

        List<HeldPack> candidates = new ArrayList<>();
        addClaimPack(candidates, pcsCase, claim);
        addDefencePacks(candidates, pcsCase);
        addHelpWithFeesCounterClaims(candidates, pcsCase);
        addGenAppPacks(candidates, pcsCase, claim);
        if (candidates.isEmpty()) {
            return List.of();
        }

        Set<UUID> sentDocumentIds = sentDocumentIds(pcsCase);
        return candidates.stream()
            .filter(heldPack -> heldPack.document() == null || !sentDocumentIds.contains(heldPack.document().getId()))
            .sorted(CASE_FILE_VIEW_ORDER)
            .toList();
    }

    private void addClaimPack(List<HeldPack> candidates, PcsCaseEntity pcsCase, ClaimEntity claim) {
        DocumentEntity claimForm = claim.getClaimFormDocument();
        if (claimForm != null && packSkipRules.shouldSkipClaimPack(pcsCase, claim)) {
            candidates.add(new HeldPack(HeldPackType.CLAIM, claimForm));
        }
    }

    private void addDefencePacks(List<HeldPack> candidates, PcsCaseEntity pcsCase) {
        if (!packSkipRules.shouldSkipDefencePack(pcsCase)) {
            return;
        }
        for (DocumentEntity document : streamOf(pcsCase.getDocuments()).toList()) {
            if (isSubmittedDefenceForm(document)) {
                candidates.add(new HeldPack(HeldPackType.RESPONSE, document));
            } else if (isIssuedCounterClaimForm(document)) {
                candidates.add(new HeldPack(HeldPackType.COUNTERCLAIM, document));
            }
        }
    }

    // No form exists until the counterclaim is issued, so the counterclaim itself is what is held.
    private void addHelpWithFeesCounterClaims(List<HeldPack> candidates, PcsCaseEntity pcsCase) {
        streamOf(pcsCase.getCounterClaims())
            .filter(HeldPackFinder::isPendingWithHelpWithFees)
            .forEach(counterClaim -> candidates.add(
                HeldPack.pendingCounterClaim(counterClaim, expectedFormFileName(counterClaim))));
    }

    // Named as the generator will name the form, so the option matches the document it becomes.
    private String expectedFormFileName(CounterClaimEntity counterClaim) {
        return counterClaimFormFilename(
            featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4),
            counterClaim.getRank(),
            defendantNumber(counterClaim)
        ) + GENERATED_DOC_EXTENSION;
    }

    private void addGenAppPacks(List<HeldPack> candidates, PcsCaseEntity pcsCase, ClaimEntity claim) {
        Set<UUID> defendantIds = partiesByRole(claim, PartyRole.DEFENDANT).stream()
            .map(PartyEntity::getId)
            .collect(Collectors.toSet());
        for (GenAppEntity genApp : streamOf(pcsCase.getGenApps()).toList()) {
            if (isIssuedWithoutNotice(genApp) || isHeldForTranslation(pcsCase, genApp, defendantIds)) {
                candidates.add(new HeldPack(HeldPackType.GEN_APP, genApp.getSubmissionDocument()));
            }
        }
    }

    private boolean isSubmittedDefenceForm(DocumentEntity document) {
        return document.getType() == DocumentType.DEFENDANT_RESPONSE
            && (document.getDefendantResponse() == null
                || document.getDefendantResponse().getStatus() == DefendantResponseStatus.SUBMITTED);
    }

    private boolean isIssuedCounterClaimForm(DocumentEntity document) {
        return document.getType() == DocumentType.COUNTERCLAIM
            && (document.getCounterClaim() == null
                || document.getCounterClaim().getStatus() == CounterClaimState.COUNTER_CLAIM_ISSUED);
    }

    private static boolean isPendingWithHelpWithFees(CounterClaimEntity counterClaim) {
        return counterClaim.getStatus() == CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED
            && StringUtils.isNotBlank(counterClaim.getHwfReferenceNumber());
    }

    private boolean isIssuedWithoutNotice(GenAppEntity genApp) {
        return genApp.getState() == GenAppState.GEN_APP_ISSUED
            && genApp.getSubmissionDocument() != null
            && genApp.getWithoutNotice() == VerticalYesNo.YES;
    }

    private boolean isHeldForTranslation(PcsCaseEntity pcsCase, GenAppEntity genApp, Set<UUID> defendantIds) {
        return genAppPackSelector.isDefendantSelfServeWithNoticeAndDocument(genApp, defendantIds)
            && packSkipRules.shouldSkipGenAppPack(pcsCase, genApp);
    }

    private Set<UUID> sentDocumentIds(PcsCaseEntity pcsCase) {
        return sentPackDocuments.sentDocumentKeys(claimActivityLogRepository.findAllByPcsCase_Id(pcsCase.getId()))
            .stream()
            .map(SentPackDocuments::documentIdOf)
            .collect(Collectors.toSet());
    }

    // A counterclaim form is filed under statements of case, so a pending counterclaim sorts with them.
    private static int categoryOrder(HeldPack heldPack) {
        String categoryId = heldPack.document() == null
            ? CaseFileCategory.STATEMENTS_OF_CASE.getId()
            : heldPack.document().getCategoryId();
        return Arrays.stream(CaseFileCategory.values())
            .filter(category -> category.getId().equals(categoryId))
            .mapToInt(CaseFileCategory::getDisplayOrder)
            .findFirst()
            .orElse(Integer.MAX_VALUE);
    }

    private static Instant submittedDate(HeldPack heldPack) {
        if (heldPack.document() != null) {
            return heldPack.document().getSubmittedDate();
        }
        LocalDateTime submitted = heldPack.pendingCounterClaim().getClaimSubmittedDate();
        return submitted == null ? null : submitted.toInstant(ZoneOffset.UTC);
    }

    private static <T> Stream<T> streamOf(Collection<T> values) {
        return values == null ? Stream.empty() : values.stream();
    }
}

package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityStatus;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.ClaimActivityType;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.HearingNoticeIssuedDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimActivityLogEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;
import static uk.gov.hmcts.reform.pcs.ccd.service.hearing.HearingNoticePersistenceService.noticeNumberOf;

/**
 * Selects the notices of hearing and hearing change notices to post. A notice is posted only while it is still the
 * notice for its hearing: the hearing still issues a notice, has not taken place, and has not been given a later
 * notice number by an edit or change, and is not cancelled. Each notice goes to the defendant it was generated for,
 * when that defendant is still on the claim, accepts post and is not served through a legal representative.
 * Claimants are never posted a notice. A party who needs Welsh was sent a Welsh notice, so notices are posted on
 * Welsh cases too. A posted notice is never posted again.
 */
@Slf4j
@Service
public class HearingNoticePackSelector {

    private static final Set<DocumentType> NOTICE_TYPES =
        Set.of(DocumentType.NOTICE_OF_HEARING, DocumentType.HEARING_CHANGE_NOTICE);

    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final SentPackDocuments sentPackDocuments;
    private final ObjectMapper objectMapper;
    private final Clock ukClock;
    private final PackSkipRules packSkipRules;

    public HearingNoticePackSelector(ClaimActivityLogRepository claimActivityLogRepository,
                                     SentPackDocuments sentPackDocuments,
                                     ObjectMapper objectMapper,
                                     @Qualifier("ukClock") Clock ukClock,
                                     PackSkipRules packSkipRules) {
        this.claimActivityLogRepository = claimActivityLogRepository;
        this.sentPackDocuments = sentPackDocuments;
        this.objectMapper = objectMapper;
        this.ukClock = ukClock;
        this.packSkipRules = packSkipRules;
    }

    public List<HearingNoticePackCandidate> findHearingNoticePackCandidates(PcsCaseEntity pcsCase) {
        if (pcsCase.getClaims().isEmpty()) {
            return List.of();
        }
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        // Hearing notices are posted to defendants only, as from release 1.4, whatever its flag says: staff chosen in
        // LaunchDarkly send them before then.
        Map<UUID, PartyRole> roleByPartyId = new HashMap<>();
        partiesByRole(claim, PartyRole.DEFENDANT).forEach(party -> roleByPartyId.put(party.getId(),
            PartyRole.DEFENDANT));

        List<ClaimActivityLogEntity> activityLog = claimActivityLogRepository.findAllByPcsCase_Id(pcsCase.getId());
        Set<String> hmcNotices = hmcNoticeKeys(activityLog);
        List<DocumentEntity> currentNotices = currentNotices(pcsCase).stream()
            .filter(notice -> !isHmcNotice(notice, hmcNotices))
            .toList();
        if (currentNotices.isEmpty()) {
            return List.of();
        }

        Set<String> sent = sentPackDocuments.sentDocumentKeys(activityLog);
        return currentNotices.stream()
            .filter(notice -> isPostable(notice.getParty(), roleByPartyId.get(notice.getParty().getId())))
            .filter(notice -> !sent.contains(SentPackDocuments.key(notice.getParty().getId(), notice.getId())))
            .map(notice -> new HearingNoticePackCandidate(roleByPartyId.get(notice.getParty().getId()),
                notice.getParty(), List.of(notice)))
            .toList();
    }

    public List<HearingNoticePackCandidate> findHmcHearingNoticePackCandidates(PcsCaseEntity pcsCase) {
        if (pcsCase.getClaims().isEmpty()) {
            return List.of();
        }
        ClaimEntity claim = pcsCase.getClaims().getFirst();
        Map<UUID, PartyRole> roleByPartyId = new HashMap<>();
        if (!packSkipRules.shouldExcludeClaimant()) {
            partiesByRole(claim, PartyRole.CLAIMANT).forEach(party -> roleByPartyId.put(party.getId(),
                PartyRole.CLAIMANT));
        }
        partiesByRole(claim, PartyRole.DEFENDANT).forEach(party -> roleByPartyId.put(party.getId(),
            PartyRole.DEFENDANT));

        List<ClaimActivityLogEntity> activityLog = claimActivityLogRepository.findAllByPcsCase_Id(pcsCase.getId());
        List<DocumentEntity> currentNotices = currentHmcNotices(pcsCase, hmcNoticeKeys(activityLog));
        if (currentNotices.isEmpty()) {
            return List.of();
        }

        Set<String> sent = sentPackDocuments.sentDocumentKeys(activityLog);
        return currentNotices.stream()
            .filter(notice -> isPostableForHmcNotice(notice.getParty(), roleByPartyId.get(notice.getParty().getId())))
            .filter(notice -> !packSkipRules.shouldSkipHmcHearingNoticePack(pcsCase, notice.getParty()))
            .filter(notice -> !sent.contains(SentPackDocuments.key(notice.getParty().getId(), notice.getId())))
            .map(notice -> new HearingNoticePackCandidate(roleByPartyId.get(notice.getParty().getId()),
                notice.getParty(), List.of(notice)))
            .toList();
    }

    // The latest notice each party was sent for each hearing that still needs one.
    private List<DocumentEntity> currentNotices(PcsCaseEntity pcsCase) {
        LocalDateTime now = LocalDateTime.now(ukClock);
        Map<String, DocumentEntity> latest = new HashMap<>();
        pcsCase.getDocuments().stream()
            .filter(document -> document.getType() != null && NOTICE_TYPES.contains(document.getType()))
            .filter(document -> document.getParty() != null && document.getHearing() != null)
            .filter(document -> isCurrentNotice(document, now))
            .forEach(document -> latest.merge(document.getHearing().getId() + ":" + document.getParty().getId(),
                document, HearingNoticePackSelector::later));
        return latest.values().stream()
            .sorted(Comparator.comparing((DocumentEntity notice) -> notice.getHearing().getHearingDate())
                .thenComparing(notice -> notice.getHearing().getId())
                .thenComparing(notice -> notice.getParty().getId()))
            .toList();
    }

    private static boolean isCurrentNotice(DocumentEntity notice, LocalDateTime now) {
        HearingEntity hearing = notice.getHearing();
        OptionalInt noticeNumber = noticeNumberOf(notice.getFileName());
        return hearing.getIssueNotice() == VerticalYesNo.YES
            && !Boolean.TRUE.equals(hearing.getCancelled())
            && hearing.getHearingDate() != null
            && !hearing.getHearingDate().isBefore(now)
            && noticeNumber.isPresent()
            && Objects.equals(hearing.getNoticeNumber(), noticeNumber.getAsInt());
    }

    // Only a hearing's first notice is generated through HMC, so every HMC notice not yet posted to its party is
    // posted, oldest first.
    private List<DocumentEntity> currentHmcNotices(PcsCaseEntity pcsCase, Set<String> hmcNotices) {
        return pcsCase.getDocuments().stream()
            .filter(document -> document.getType() == DocumentType.NOTICE_OF_HEARING)
            .filter(document -> isHmcNotice(document, hmcNotices))
            .sorted(Comparator.comparing(DocumentEntity::getSubmittedDate,
                                         Comparator.nullsFirst(Comparator.<Instant>naturalOrder()))
                .thenComparing(notice -> notice.getParty().getId()))
            .toList();
    }

    // A notice generated for a hearing listed through HMC has an audit row (HearingNoticeIssuedDetails) naming the
    // party it was issued to and its document. Neither path posts a document the other one owns.
    private static boolean isHmcNotice(DocumentEntity document, Set<String> hmcNotices) {
        return document.getParty() != null && document.getDocumentId() != null
            && hmcNotices.contains(SentPackDocuments.key(document.getParty().getId(), document.getDocumentId()));
    }

    private Set<String> hmcNoticeKeys(List<ClaimActivityLogEntity> activityLog) {
        Set<String> keys = new HashSet<>();
        activityLog.stream()
            .filter(entry -> entry.getActivityType() == ClaimActivityType.DOCUMENTS_CREATED)
            .filter(entry -> entry.getStatus() == ClaimActivityStatus.SUCCESS)
            .filter(entry -> entry.getParty() != null && entry.getDetails() != null)
            .filter(entry -> entry.getDetails().contains("\"hmcHearingId\""))
            .forEach(entry -> {
                try {
                    HearingNoticeIssuedDetails issued =
                        objectMapper.readValue(entry.getDetails(), HearingNoticeIssuedDetails.class);
                    if (issued.hmcHearingId() != null && issued.documentId() != null) {
                        keys.add(SentPackDocuments.key(entry.getParty().getId(), issued.documentId()));
                    }
                } catch (Exception e) {
                    // The notice can't be told from an upload, so it isn't posted: an error is logged to say why.
                    log.error("Unreadable hearing notice audit details on activity row {}: its notice is not posted",
                              entry.getId(), e);
                }
            });
        return keys;
    }


    private static DocumentEntity later(DocumentEntity first, DocumentEntity second) {
        Comparator<DocumentEntity> byCreation = Comparator.comparing(DocumentEntity::getSubmittedDate,
            Comparator.nullsFirst(Comparator.<Instant>naturalOrder()));
        return byCreation.compare(first, second) >= 0 ? first : second;
    }

    private static boolean isPostable(PartyEntity party, PartyRole role) {
        if (role == null || party.isRemoved() || !PostalPreferences.wantsPost(party)) {
            return false;
        }
        return role != PartyRole.DEFENDANT || !PostalPreferences.isRepresented(party);
    }

    private static boolean isPostableForHmcNotice(PartyEntity party, PartyRole role) {
        if (role == null || party.isRemoved() || !PostalPreferences.wantsPost(party)) {
            return false;
        }
        // Unlike the PCS hearing notice pack, a represented claimant is not posted to either: any party with a
        // legal representative is served through them.
        return !PostalPreferences.isRepresented(party);
    }

}

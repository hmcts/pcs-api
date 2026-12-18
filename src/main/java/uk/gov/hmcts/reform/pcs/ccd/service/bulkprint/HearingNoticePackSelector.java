package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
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
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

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
@Service
public class HearingNoticePackSelector {

    private static final Set<DocumentType> NOTICE_TYPES =
        Set.of(DocumentType.NOTICE_OF_HEARING, DocumentType.HEARING_CHANGE_NOTICE);
    private static final String HMC_LISTED_STATUS = "LISTED";
    private static final String HMC_FIXED_LISTING_STATUS = "FIXED";
    private static final Pattern HMC_NOTICE_NUMBER = Pattern.compile("^Hearing Notice (\\d+)(?:[ .].*)?$");


    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final SentPackDocuments sentPackDocuments;
    private final Clock ukClock;
    private final PackSkipRules packSkipRules;

    public HearingNoticePackSelector(ClaimActivityLogRepository claimActivityLogRepository,
                                     SentPackDocuments sentPackDocuments,
                                     @Qualifier("ukClock") Clock ukClock,
                                     PackSkipRules packSkipRules) {
        this.claimActivityLogRepository = claimActivityLogRepository;
        this.sentPackDocuments = sentPackDocuments;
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

        List<DocumentEntity> currentNotices = currentNotices(pcsCase);
        if (currentNotices.isEmpty()) {
            return List.of();
        }

        Set<String> sent =
            sentPackDocuments.sentDocumentKeys(claimActivityLogRepository.findAllByPcsCase_Id(pcsCase.getId()));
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

        List<DocumentEntity> currentNotices = currentHmcNotices(pcsCase);
        if (currentNotices.isEmpty()) {
            return List.of();
        }

        Set<String> sent =
            sentPackDocuments.sentDocumentKeys(claimActivityLogRepository.findAllByPcsCase_Id(pcsCase.getId()));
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

    private List<DocumentEntity> currentHmcNotices(PcsCaseEntity pcsCase) {
        Map<String, DocumentEntity> latest = new HashMap<>();
        pcsCase.getDocuments().stream()
            .filter(document -> document.getType() == DocumentType.NOTICE_OF_HEARING)
            .filter(document -> document.getParty() != null)
            .filter(document -> document.getHearing() != null && document.getHearing().getHmcHearingId() != null)
            .filter(this::isCurrentHmcNotice)
            .forEach(document -> latest.merge(document.getHearing().getId() + ":" + document.getParty().getId(),
                document, HearingNoticePackSelector::later));
        return latest.values().stream()
            .sorted(Comparator.comparing((DocumentEntity notice) -> notice.getHearing().getHmcHearingId())
                .thenComparing(notice -> notice.getParty().getId()))
            .toList();
    }

    private boolean isCurrentHmcNotice(DocumentEntity notice) {
        HearingEntity hearing = notice.getHearing();
        Matcher matcher = HMC_NOTICE_NUMBER.matcher(notice.getFileName() == null ? "" : notice.getFileName());
        if (!matcher.matches()
            || !Objects.equals(hearing.getNoticeNumber(), Integer.parseInt(matcher.group(1)))
            || !HMC_LISTED_STATUS.equals(hearing.getHmcHearingStatus())) {
            return false;
        }
        return plannedHearingRepository.findFirstByHearingOrderByPcsPlannedHearingVersionDesc(hearing)
            .map(planned -> FIXED_LISTING_STATUS.equals(planned.getListingStatusKey()))
            .orElse(false);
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

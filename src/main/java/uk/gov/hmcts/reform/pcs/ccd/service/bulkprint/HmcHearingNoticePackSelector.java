package uk.gov.hmcts.reform.pcs.ccd.service.bulkprint;

import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.hearing.HearingEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.ClaimActivityLogRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PlannedHearingRepository;

import java.time.Instant;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper.partiesByRole;


/**
 * Selects the HMC hearing notices to post. A notice is posted only while it is still the notice for its hearing:
 * the hearing is listed with a fixed planned version and has not been given a later notice number. Each notice
 * goes to the party it was generated for, so a without-notice hearing's notices reach only the parties chosen to
 * be notified. The party must still be on the claim, accept post and have no legal representative; a party who
 * needs documents in an alternative format is skipped. Claimants are left out when the release 1.4 flag excludes
 * them from every pack. A posted notice is never posted again.
 */
@Service
public class HmcHearingNoticePackSelector {

    private static final String LISTED_HMC_STATUS = "LISTED";
    private static final String FIXED_LISTING_STATUS = "FIXED";
    private static final Pattern HMC_NOTICE_NUMBER = Pattern.compile("^Hearing Notice (\\d+)(?:[ .].*)?$");

    private final ClaimActivityLogRepository claimActivityLogRepository;
    private final PlannedHearingRepository plannedHearingRepository;
    private final SentPackDocuments sentPackDocuments;
    private final PackSkipRules packSkipRules;

    public HmcHearingNoticePackSelector(ClaimActivityLogRepository claimActivityLogRepository,
                                     PlannedHearingRepository plannedHearingRepository,
                                     SentPackDocuments sentPackDocuments,
                                     PackSkipRules packSkipRules) {
        this.claimActivityLogRepository = claimActivityLogRepository;
        this.plannedHearingRepository = plannedHearingRepository;
        this.sentPackDocuments = sentPackDocuments;
        this.packSkipRules = packSkipRules;
    }

    public List<HearingNoticePackCandidate> findHearingNoticePackCandidates(PcsCaseEntity pcsCase) {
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

        List<DocumentEntity> currentNotices = currentNotices(pcsCase);
        if (currentNotices.isEmpty()) {
            return List.of();
        }

        Set<String> sent =
            sentPackDocuments.sentDocumentKeys(claimActivityLogRepository.findAllByPcsCase_Id(pcsCase.getId()));
        return currentNotices.stream()
            .filter(notice -> isPostable(notice.getParty(), roleByPartyId.get(notice.getParty().getId())))
            .filter(notice -> !packSkipRules.shouldSkipHmcHearingNoticePack(pcsCase, notice.getParty()))
            .filter(notice -> !sent.contains(SentPackDocuments.key(notice.getParty().getId(), notice.getId())))
            .map(notice -> new HearingNoticePackCandidate(roleByPartyId.get(notice.getParty().getId()),
                notice.getParty(), List.of(notice)))
            .toList();
    }

    // The latest notice each party was sent for each hearing that still needs one.
    private List<DocumentEntity> currentNotices(PcsCaseEntity pcsCase) {
        Map<String, DocumentEntity> latest = new HashMap<>();
        pcsCase.getDocuments().stream()
            .filter(document -> document.getType() == DocumentType.NOTICE_OF_HEARING)
            .filter(document -> document.getParty() != null)
            .filter(document -> document.getHearing() != null && document.getHearing().getHmcHearingId() != null)
            .filter(this::isCurrentNotice)
            .forEach(document -> latest.merge(document.getHearing().getId() + ":" + document.getParty().getId(),
                document, HmcHearingNoticePackSelector::later));
        return latest.values().stream()
            .sorted(Comparator.comparing((DocumentEntity notice) -> notice.getHearing().getHmcHearingId())
                .thenComparing(notice -> notice.getParty().getId()))
            .toList();
    }

    private boolean isCurrentNotice(DocumentEntity notice) {
        HearingEntity hearing = notice.getHearing();
        Matcher matcher = HMC_NOTICE_NUMBER.matcher(notice.getFileName() == null ? "" : notice.getFileName());
        if (!matcher.matches()
            || !Objects.equals(hearing.getNoticeNumber(), Integer.parseInt(matcher.group(1)))
            || !LISTED_HMC_STATUS.equals(hearing.getHmcHearingStatus())) {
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
        // Unlike the PCS hearing notice pack, a represented claimant is not posted to either: any party with a
        // legal representative is served through them.
        return !PostalPreferences.isRepresented(party);
    }
}

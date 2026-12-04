package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.CaseDetailsTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimantContactTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.StatementOfTruthTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeServiceMethodTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.RentArrearsTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.SummaryTab;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.DATE_FORMATTER;

/**
 * Adds to the tabs the citizen claim answers that the ExUI claim does not record: every method a notice
 * was served by, an England notice type or reason for not serving notice, the date of a notice served by a
 * method ExUI records a time for, the arrears on the date notice was served and how the
 * arrears are proved. Behind the private landlord make a claim flag. A claim for a property in Wales gets them
 * only when a private landlord made it.
 */
@Component
@RequiredArgsConstructor
public class CitizenClaimTabDetailsBuilder {

    private static final DateTimeFormatter SUMMARY_DATE_FORMATTER = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private final FeatureToggleService featureToggleService;

    public void addNoticeDetails(NoticeTabDetails noticeTabDetails, PcsCaseEntity pcsCaseEntity) {
        Optional<NoticeOfPossessionEntity> notice = mainClaim(pcsCaseEntity)
            .map(ClaimEntity::getNoticeOfPossession);
        if (noticeTabDetails == null || notice.isEmpty() || !applies(pcsCaseEntity)) {
            return;
        }
        NoticeOfPossessionEntity noticeEntity = notice.get();

        if (noticeEntity.getNoticeServed() == YesOrNo.NO) {
            if (StringUtils.isNotBlank(noticeEntity.getNoticeStatement())) {
                noticeTabDetails.setStatement(noticeEntity.getNoticeStatement());
            }
            return;
        }
        if (noticeEntity.getNoticeServed() != YesOrNo.YES) {
            return;
        }

        if (StringUtils.isNotBlank(noticeEntity.getNoticeType())) {
            noticeTabDetails.setTypeOfNoticeServed(noticeEntity.getNoticeType());
        }
        if (noticeEntity.getNoticeDateTime() == null && noticeEntity.getNoticeDate() != null) {
            noticeTabDetails.setNoticeDate(noticeEntity.getNoticeDate().format(DATE_FORMATTER));
        }

        List<ListValue<NoticeServiceMethodTabDetails>> methods = serviceMethods(noticeEntity).stream()
            .map(method -> ListValue.<NoticeServiceMethodTabDetails>builder()
                .id(method.getId() != null ? method.getId().toString() : null)
                .value(NoticeServiceMethodTabDetails.builder()
                           .method(method.getMethod().getLabel())
                           .dateServed(format(method.getServedDate(), DATE_FORMATTER))
                           .details(method.getDetails())
                           .build())
                .build())
            .toList();
        if (!methods.isEmpty()) {
            noticeTabDetails.setNoticeServiceMethods(methods);
        }
    }

    public void addRentArrearsDetails(RentArrearsTabDetails rentArrearsTabDetails, PcsCaseEntity pcsCaseEntity) {
        if (rentArrearsTabDetails == null || !applies(pcsCaseEntity)) {
            return;
        }
        addArrearsFigures(rentArrearsTabDetails, pcsCaseEntity, DATE_FORMATTER);
        mainClaim(pcsCaseEntity)
            .map(ClaimEntity::getRentArrears)
            .map(RentArrearsEntity::getProofType)
            .map(CitizenClaimRentProofType::getLabel)
            .ifPresent(rentArrearsTabDetails::setProofType);
    }

    public void addSummaryDetails(SummaryTab summaryTab, PcsCaseEntity pcsCaseEntity) {
        if (summaryTab == null || !applies(pcsCaseEntity)) {
            return;
        }
        if (summaryTab.getRentArrearsDetails() != null) {
            addArrearsFigures(summaryTab.getRentArrearsDetails(), pcsCaseEntity, SUMMARY_DATE_FORMATTER);
        }
        if (isCitizenClaim(pcsCaseEntity) && summaryTab.getClaimantDetails() != null) {
            summaryTab.getClaimantDetails().setOtherClaimantNames(otherClaimantNames(pcsCaseEntity));
        }

        Optional<NoticeOfPossessionEntity> notice = mainClaim(pcsCaseEntity)
            .map(ClaimEntity::getNoticeOfPossession)
            .filter(noticeEntity -> noticeEntity.getNoticeServed() == YesOrNo.YES);
        if (notice.isEmpty()) {
            return;
        }
        NoticeOfPossessionEntity noticeEntity = notice.get();
        String methods = serviceMethods(noticeEntity).stream()
            .map(method -> method.getMethod().getLabel())
            .collect(Collectors.joining(", "));
        String servedDate = noticeEntity.getNoticeDateTime() == null
            ? format(noticeEntity.getNoticeDate(), SUMMARY_DATE_FORMATTER) : null;
        if (methods.isEmpty() && servedDate == null) {
            return;
        }

        uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.NoticeTabDetails summaryNotice =
            Optional.ofNullable(summaryTab.getNoticeDetails())
                .orElseGet(uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.NoticeTabDetails::new);
        if (!methods.isEmpty()) {
            summaryNotice.setNoticeMethod(methods);
        }
        if (summaryNotice.getNoticeServedDate() == null && servedDate != null) {
            summaryNotice.setNoticeServedDate(servedDate);
        }
        summaryTab.setNoticeDetails(summaryNotice);
    }

    /**
     * Adds what only a citizen claim records to the Case Details tab: every claimant, the first claimant's contact
     * preferences, the statement of truth and the language the claim was made in. Legal representative claims keep
     * the tab they had.
     */
    public void addCaseDetails(CaseDetailsTab caseDetailsTab, PcsCaseEntity pcsCaseEntity) {
        if (caseDetailsTab == null || !isCitizenClaim(pcsCaseEntity)) {
            return;
        }
        ClaimEntity claim = mainClaim(pcsCaseEntity).orElseThrow();

        if (caseDetailsTab.getClaimDetails() != null && claim.getLanguageUsed() != null) {
            caseDetailsTab.getClaimDetails().setLanguageUsed(claim.getLanguageUsed().getLabel());
        }
        if (caseDetailsTab.getClaimantInformation() != null) {
            caseDetailsTab.getClaimantInformation().setOtherClaimantNames(otherClaimantNames(pcsCaseEntity));
        }
        if (caseDetailsTab.getClaimantContactDetails() != null) {
            claimants(claim).stream().findFirst()
                .ifPresent(claimant -> addContactPreferences(caseDetailsTab.getClaimantContactDetails(), claimant));
        }
        StatementOfTruthEntity statementOfTruth = claim.getStatementOfTruth();
        if (statementOfTruth != null) {
            caseDetailsTab.setStatementOfTruthDetails(StatementOfTruthTabDetails.builder()
                .fullName(statementOfTruth.getFullName())
                .positionHeld(statementOfTruth.getPositionHeld())
                .dateSigned(statementOfTruth.getCompletedDate() != null
                                ? statementOfTruth.getCompletedDate().format(DATE_FORMATTER) : null)
                .build());
        }
    }

    /**
     * Whether the citizen claim answers are added: the flag is on and, for a case in Wales, whose tabs are built
     * by the Wales builders from what a legal representative records, the claim is a private landlord's.
     */
    public boolean applies(PcsCaseEntity pcsCaseEntity) {
        return featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)
            && pcsCaseEntity != null
            && (pcsCaseEntity.getLegislativeCountry() != LegislativeCountry.WALES
                || isPrivateLandlordClaim(pcsCaseEntity));
    }

    private boolean isCitizenClaim(PcsCaseEntity pcsCaseEntity) {
        return featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)
            && pcsCaseEntity != null
            && isPrivateLandlordClaim(pcsCaseEntity);
    }

    private static boolean isPrivateLandlordClaim(PcsCaseEntity pcsCaseEntity) {
        return mainClaim(pcsCaseEntity)
            .map(ClaimEntity::isCitizenClaim)
            .orElse(false);
    }

    private void addArrearsFigures(RentArrearsTabDetails rentArrearsTabDetails, PcsCaseEntity pcsCaseEntity,
                                   DateTimeFormatter dateFormatter) {
        Optional<ClaimEntity> claim = mainClaim(pcsCaseEntity);
        Optional<RentArrearsEntity> rentArrears = claim.map(ClaimEntity::getRentArrears);
        if (rentArrears.isEmpty()) {
            return;
        }
        RentArrearsEntity rentArrearsEntity = rentArrears.get();

        if (rentArrearsEntity.getTotalRentArrearsDate() != null) {
            rentArrearsTabDetails.setArrearsTotalDate(format(rentArrearsEntity.getTotalRentArrearsDate(),
                                                             dateFormatter));
        }
        if (rentArrearsEntity.getArrearsAtNoticeDate() != null) {
            rentArrearsTabDetails.setArrearsAtNoticeDate(formatMoney(rentArrearsEntity.getArrearsAtNoticeDate()));
            claim.map(ClaimEntity::getNoticeOfPossession)
                .map(NoticeOfPossessionEntity::getNoticeDate)
                .ifPresent(date -> rentArrearsTabDetails.setArrearsAtNoticeServedDate(format(date, dateFormatter)));
        }
    }

    private static List<PartyEntity> claimants(ClaimEntity claim) {
        if (claim.getClaimParties() == null) {
            return List.of();
        }
        return claim.getClaimParties().stream()
            .filter(claimParty -> claimParty.getRole() == PartyRole.CLAIMANT)
            .map(ClaimPartyEntity::getParty)
            .filter(party -> !party.isRemoved())
            .toList();
    }

    private static String otherClaimantNames(PcsCaseEntity pcsCaseEntity) {
        String names = mainClaim(pcsCaseEntity).stream()
            .flatMap(claim -> claimants(claim).stream().skip(1))
            .map(PartyEntity::getOrgName)
            .filter(StringUtils::isNotBlank)
            .collect(Collectors.joining(", "));
        return names.isEmpty() ? null : names;
    }

    private static void addContactPreferences(ClaimantContactTabDetails contactDetails, PartyEntity claimant) {
        ContactPreferencesEntity preferences = claimant.getContactPreferences();
        if (preferences == null) {
            return;
        }
        contactDetails.setContactByEmail(label(preferences.getContactByEmail()));
        contactDetails.setContactByPost(label(preferences.getContactByPost()));
        contactDetails.setContactByText(label(preferences.getContactByText()));
        if (preferences.getContactByText() == VerticalYesNo.YES) {
            contactDetails.setTextMessageNumber(claimant.getTextMessageNumber());
        }
    }

    private static String label(VerticalYesNo answer) {
        return answer != null ? answer.getLabel() : null;
    }

    private static List<NoticeServiceMethodEntity> serviceMethods(NoticeOfPossessionEntity notice) {
        if (notice.getServiceMethods() == null) {
            return List.of();
        }
        return notice.getServiceMethods().stream()
            .filter(method -> method.getMethod() != null)
            .toList();
    }

    private static Optional<ClaimEntity> mainClaim(PcsCaseEntity pcsCaseEntity) {
        if (pcsCaseEntity == null || pcsCaseEntity.getClaims() == null) {
            return Optional.empty();
        }
        return pcsCaseEntity.getClaims().stream().findFirst();
    }

    private static String format(LocalDate date, DateTimeFormatter formatter) {
        return date != null ? date.format(formatter) : null;
    }

    private static String formatMoney(BigDecimal amount) {
        BigDecimal value = amount.stripTrailingZeros().scale() <= 0 ? amount.stripTrailingZeros() : amount;
        return "£" + value.toPlainString();
    }
}

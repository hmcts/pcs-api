package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.CaseDetailsTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimantContactTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.StatementOfTruthTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.SummaryTab;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ClaimPartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.DATE_FORMATTER;

/**
 * Adds to the tabs what only a citizen claim shows: the other claimants, the first claimant's contact preferences,
 * the statement of truth and the language the claim was made in. Legal representative claims do not show them.
 * Behind the private landlord make a claim flag.
 */
@Component
@RequiredArgsConstructor
public class CitizenClaimTabDetailsBuilder {

    private final FeatureToggleService featureToggleService;

    public void addSummaryOtherClaimantNames(SummaryTab summaryTab, PcsCaseEntity pcsCaseEntity) {
        if (summaryTab == null || summaryTab.getClaimantDetails() == null || !isCitizenClaim(pcsCaseEntity)) {
            return;
        }
        summaryTab.getClaimantDetails().setOtherClaimantNames(otherClaimantNames(pcsCaseEntity));
    }

    /**
     * Adds every claimant, the first claimant's contact preferences, the statement of truth and the language the
     * claim was made in to the Case Details tab.
     */
    public void addCaseDetails(CaseDetailsTab caseDetailsTab, PcsCaseEntity pcsCaseEntity) {
        if (caseDetailsTab == null || !isCitizenClaim(pcsCaseEntity)) {
            return;
        }
        ClaimEntity claim = Optional.ofNullable(pcsCaseEntity).map(PcsCaseEntity::getMainClaim).orElseThrow();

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

    private boolean isCitizenClaim(PcsCaseEntity pcsCaseEntity) {
        return featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)
            && pcsCaseEntity != null
            && hasCitizenClaim(pcsCaseEntity);
    }

    private static boolean hasCitizenClaim(PcsCaseEntity pcsCaseEntity) {
        return Optional.ofNullable(pcsCaseEntity).map(PcsCaseEntity::getMainClaim)
            .map(ClaimEntity::isCitizenClaim)
            .orElse(false);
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
        String names = Optional.ofNullable(pcsCaseEntity).map(PcsCaseEntity::getMainClaim).stream()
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

}

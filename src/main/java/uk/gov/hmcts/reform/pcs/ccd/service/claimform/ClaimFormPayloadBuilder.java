package uk.gov.hmcts.reform.pcs.ccd.service.claimform;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.CombinedLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsOrBreachOfTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.SecureOrFlexibleDiscretionaryGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.DiscretionaryGroundWales;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.AsbProhibitedConductEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundCategory;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.TenancyLicenceEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.PossessionAlternativesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseReferenceFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormPayload;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormGround;
import uk.gov.hmcts.reform.pcs.document.model.claimform.ClaimFormNoticeMethodRow;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatAntisocialGroundLabel;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatEstateManagementLabel;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatGbp;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatGroundLabel;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatRentArrearsOrBreachLabel;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatLongDate;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatNoticeTime;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatRentFrequency;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.formatTenancyLabel;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.isNo;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.isPopulated;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.isYes;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.toClaimFormAddress;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.toLabel;
import static uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimFormFormatter.yesOrNoToVertical;
import static uk.gov.hmcts.reform.pcs.ccd.service.form.FormFieldFormatter.formatUkDate;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

/**
 * Builds {@link ClaimFormPayload} from a {@link PcsCaseEntity}.
 *
 * <p>One {@code mapXxx} method per source entity; each takes that entity (nullable for optional
 * relations) plus the payload builder and writes its fields. {@link #build(PcsCaseEntity)} runs
 * them in turn. Fields with no data source yet are left null or false, so the template's
 * conditional blocks do not render them.</p>
 */
@Service
public class ClaimFormPayloadBuilder {

    private static final Set<CombinedLicenceType> INTRO_DEMOTED_OTHER_TYPES = Set.of(
        CombinedLicenceType.INTRODUCTORY_TENANCY,
        CombinedLicenceType.DEMOTED_TENANCY,
        CombinedLicenceType.EXCLUDED_TENANCY,
        CombinedLicenceType.OTHER
    );

    private final CaseReferenceFormatter caseReferenceFormatter;
    private final ClaimFormPartyMapper partyMapper;
    private final Clock ukClock;
    private final FeatureToggleService featureToggleService;

    public ClaimFormPayloadBuilder(CaseReferenceFormatter caseReferenceFormatter,
                                   ClaimFormPartyMapper partyMapper,
                                   @Qualifier("ukClock") Clock ukClock,
                                   FeatureToggleService featureToggleService) {
        this.caseReferenceFormatter = caseReferenceFormatter;
        this.partyMapper = partyMapper;
        this.ukClock = ukClock;
        this.featureToggleService = featureToggleService;
    }

    public ClaimFormPayload build(PcsCaseEntity pcsCase) {
        final ClaimEntity claim = pcsCase.getClaims().getFirst();
        final ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder = ClaimFormPayload.builder();

        mapCase(pcsCase, payloadBuilder);
        mapClaim(claim, payloadBuilder);

        final List<PartyEntity> claimants = partiesByRole(claim, PartyRole.CLAIMANT);
        final List<PartyEntity> defendants = partiesByRole(claim, PartyRole.DEFENDANT);
        partyMapper.mapClaimant(claimants, payloadBuilder);
        partyMapper.mapDefendants(defendants, pcsCase.getPropertyAddress(), payloadBuilder);
        partyMapper.mapUnderlessees(partiesByRole(claim, PartyRole.UNDERLESSEE_OR_MORTGAGEE), payloadBuilder);

        mapGrounds(claim.getClaimGrounds(), pcsCase.getTenancyLicence(), payloadBuilder);
        mapNotice(claim.getNoticeOfPossession(), claim.isPrivateLandlordClaim(), payloadBuilder);
        mapTenancyLicence(pcsCase.getTenancyLicence(), payloadBuilder);
        mapRentArrears(claim.getRentArrears(), payloadBuilder);
        mapAsbProhibitedConduct(claim.getAsbProhibitedConductEntity(), payloadBuilder);
        mapPossessionAlternatives(claim.getPossessionAlternativesEntity(), payloadBuilder);
        mapRequiredDocuments(claim, payloadBuilder);
        mapStatementOfTruth(claim.getStatementOfTruth(), payloadBuilder);

        partyMapper.mapCaseName(claimants, defendants, payloadBuilder);
        mapClaimDetailsShowFlags(pcsCase, claim, payloadBuilder);

        return payloadBuilder.build();
    }

    /**
     * Section visibility flags that depend on country, tenancy, grounds and notice, so they are
     * computed after the individual mappers have populated their source data.
     */
    private void mapClaimDetailsShowFlags(PcsCaseEntity pcsCase, ClaimEntity claim,
                                          ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        boolean isWales = isWalesClaim(pcsCase);
        boolean isEngland = !isWales;
        boolean isIntroDemotedOther = isIntroDemotedOtherTenancy(pcsCase.getTenancyLicence());
        List<ClaimGroundEntity> grounds = groundsExcludingNoGroundsSentinel(claim.getClaimGrounds());
        boolean hasOtherGround = anyGroundIsOther(grounds);
        boolean hasWalesAsbGround = anyGroundHasCode(grounds, "ANTISOCIAL_BEHAVIOUR_S157");
        boolean noticeServedYes = isNoticeServedYes(claim.getNoticeOfPossession());
        boolean enableExemptLandlordQuestion = showExemptLandlordQuestion();

        // One "Why is the claimant claiming possession?" row per Absolute/Other/No-grounds answer.
        payloadBuilder.whyClaimingPossessionGrounds(whyClaimingPossessionGrounds(claim.getClaimGrounds()));
        // England-only: Wales "Other" shares CombinedLicenceType.OTHER, but the grounds yes/no
        // question belongs to the England intro/demoted/other journey, not the Wales flow.
        payloadBuilder.showGroundsYesNoQuestion(isEngland && isIntroDemotedOther);
        // "Description of grounds" covers any England "Other" ground (intro/demoted/other or assured), and the
        // "Others" ground of a private landlord's Wales claim, which social landlord Wales claims have no
        // equivalent of.
        payloadBuilder.showDescriptionOfGrounds(
            (isEngland || claim.isPrivateLandlordClaim()) && hasOtherGround);
        payloadBuilder.showAsbSection(isWales && hasWalesAsbGround && claim.getAsbProhibitedConductEntity() != null);
        // Manage Case does not ask for the type of notice served in England, so it shows only when one was recorded.
        boolean hasNoticeType = claim.getNoticeOfPossession() != null
            && isPopulated(claim.getNoticeOfPossession().getNoticeType());
        payloadBuilder.showNoticeType(noticeServedYes && (isWales || hasNoticeType));
        // The Wales-only sections show only when the claimant was asked them: a citizen claim for a property in
        // Wales is not, and would otherwise print their headings above empty rows.
        payloadBuilder.showPcscSection(isWales && pcscAnswered(claim.getAsbProhibitedConductEntity()));
        payloadBuilder.showRequiredDocumentsSection(isWales && requiredDocumentsAnswered(claim));
        // The exempt-landlord question comes from the Housing (Wales) Act 2014, so it is Wales-only.
        payloadBuilder.showExemptLandlordQuestion(
            isWales && enableExemptLandlordQuestion && claim.getIsExemptLandlord() != null);
        // Tenancy-copy rows are England-only (Wales never captures the answer) and show only when
        // the claimant answered, so an unanswered question hides the row instead of a blank value.
        TenancyLicenceEntity tenancyLicence = pcsCase.getTenancyLicence();
        boolean tenancyCopyAnswered = tenancyLicence != null && tenancyLicence.getHasCopyOfTenancyLicence() != null;
        payloadBuilder.showTenancyUploadedQuestion(isEngland && tenancyCopyAnswered);
        mapPrivateLandlordGroundFlags(claim, grounds, payloadBuilder);
    }

    private static void mapPrivateLandlordGroundFlags(ClaimEntity claim, List<ClaimGroundEntity> grounds,
                                                      ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        payloadBuilder.isPrivateLandlordClaim(claim.isPrivateLandlordClaim());
        payloadBuilder.showPrivateLandlordAssuredGrounds(grounds.stream().anyMatch(
            g -> g.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_MANDATORY
                || g.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_ASSURED_DISCRETIONARY));
        payloadBuilder.showRegulatedGrounds(grounds.stream().anyMatch(
            g -> g.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_MANDATORY
                || g.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_DISCRETIONARY));
        // Ground 1 of a regulated tenancy is held as a rent arrears ground only when the claimant is owed rent.
        Optional<ClaimGroundEntity> regulatedGround1 = grounds.stream()
            .filter(g -> g.getCategory() == ClaimGroundCategory.PRIVATE_LANDLORD_REGULATED_DISCRETIONARY
                && PrivateLandlordRegulatedGround.REGULATED_GROUND_1.name().equals(g.getCode()))
            .findFirst();
        payloadBuilder.showRegulatedOwedRent(regulatedGround1.isPresent());
        payloadBuilder.regulatedOwedRentYesNo(regulatedGround1
            .map(g -> Boolean.TRUE.equals(g.getIsRentArrears()) ? VerticalYesNo.YES : VerticalYesNo.NO)
            .map(VerticalYesNo::getLabel)
            .orElse(null));
    }

    private static boolean pcscAnswered(AsbProhibitedConductEntity asb) {
        return asb != null && (asb.getClaimingStandardContract() != null || asb.getPeriodicContractAgreed() != null);
    }

    private static boolean requiredDocumentsAnswered(ClaimEntity claim) {
        return claim.getEnergyPerformanceCertificateProvided() != null
            || claim.getGasSafetyReportProvided() != null
            || claim.getElectricalInstallationConditionProvided() != null;
    }

    private static boolean isWalesClaim(PcsCaseEntity pcsCase) {
        return pcsCase.getLegislativeCountry() == LegislativeCountry.WALES;
    }

    // A regulated tenancy is claimed on its own list of grounds, so it is never asked whether there are grounds.
    private static String groundsYesNoLabel(TenancyLicenceEntity tenancy, VerticalYesNo answer) {
        boolean regulated = tenancy != null && tenancy.getType() == CombinedLicenceType.REGULATED_TENANCY;
        return regulated ? null : answer.getLabel();
    }

    private static boolean isIntroDemotedOtherTenancy(TenancyLicenceEntity tenancy) {
        return tenancy != null
            && tenancy.getType() != null
            && INTRO_DEMOTED_OTHER_TYPES.contains(tenancy.getType());
    }

    private static List<ClaimGroundEntity> groundsExcludingNoGroundsSentinel(Collection<ClaimGroundEntity> grounds) {
        if (grounds == null) {
            return Collections.emptyList();
        }
        return grounds.stream()
            .filter(g -> g.getCategory() != ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS)
            .toList();
    }

    // D13 "Why is the claimant claiming possession?": the intro/demoted/other journey asks this general
    // question (rather than "...under this ground?") for the No-grounds, Absolute and Other grounds, so
    // their answers feed this single row. mapGrounds excludes the same grounds from the per-ground D12
    // list so the text is not shown twice. Absolute and Other can both be selected, so the answers are
    // combined in a stable order (no-grounds, absolute, other).
    private static List<ClaimFormGround> whyClaimingPossessionGrounds(Collection<ClaimGroundEntity> grounds) {
        if (grounds == null) {
            return Collections.emptyList();
        }
        return grounds.stream()
            .filter(ClaimFormPayloadBuilder::isWhyClaimingPossessionGround)
            .filter(g -> isPopulated(g.getReason()))
            .sorted(Comparator.comparingInt(ClaimFormPayloadBuilder::whyClaimingPossessionOrder))
            .map(g -> ClaimFormGround.builder()
                .nameAndNumber(whyClaimingPossessionGroundName(g))
                .reasonFreeText(g.getReason())
                .hasReason(true)
                .build())
            .toList();
    }

    // Bracket label: the Other ground reads "Other grounds" (its journey heading); no-grounds reads
    // "No grounds" so the row renders "Why is the claimant claiming possession? (No grounds)".
    private static String whyClaimingPossessionGroundName(ClaimGroundEntity ground) {
        return "OTHER".equals(ground.getCode()) ? "Other grounds" : formatGroundLabel(ground);
    }

    // The grounds whose reason answers the general "Why are you claiming possession?" question.
    private static boolean isWhyClaimingPossessionGround(ClaimGroundEntity ground) {
        if (ground.getCategory() == ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS) {
            return true;
        }
        return ground.getCategory() == ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER
            && ("ABSOLUTE_GROUNDS".equals(ground.getCode()) || "OTHER".equals(ground.getCode()));
    }

    private static int whyClaimingPossessionOrder(ClaimGroundEntity ground) {
        if (ground.getCategory() == ClaimGroundCategory.INTRODUCTORY_DEMOTED_OTHER_NO_GROUNDS) {
            return 0;
        }
        return "ABSOLUTE_GROUNDS".equals(ground.getCode()) ? 1 : 2;
    }

    private static ClaimFormGround toClaimFormGround(ClaimGroundEntity ground) {
        return ClaimFormGround.builder()
            .nameAndNumber(formatGroundLabel(ground))
            .reasonFreeText(ground.getReason())
            .hasReason(isPopulated(ground.getReason()))
            .build();
    }

    // Antisocial conditions and ground 1 (rent arrears / breach of tenancy) are parent-checkbox
    // grounds: the form names them "<parent>: <child>", emitting one row per selected child (parent
    // repeated). Rent arrears has no free-text reason, so it never produces a reason row. All other
    // grounds map one-to-one.
    private static List<ClaimFormGround> toClaimFormGrounds(ClaimGroundEntity ground) {
        if (ground.getCategory() == ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL) {
            return List.of(parentChildGround(formatAntisocialGroundLabel(ground), ground.getReason()));
        }
        if (ground.getCategory() == ClaimGroundCategory.WALES_STANDARD_OTHER_ESTATE_MANAGEMENT
            || ground.getCategory() == ClaimGroundCategory.WALES_SECURE_ESTATE_MANAGEMENT) {
            return List.of(parentChildGround(formatEstateManagementLabel(ground), ground.getReason()));
        }
        if (isRentArrearsOrBreachGround(ground)) {
            List<ClaimFormGround> rows = new ArrayList<>();
            if (Boolean.TRUE.equals(ground.getIsRentArrears())) {
                rows.add(parentChildGround(
                    formatRentArrearsOrBreachLabel(ground, RentArrearsOrBreachOfTenancy.RENT_ARREARS), null));
            }
            if (isPopulated(ground.getReason())) {
                rows.add(parentChildGround(
                    formatRentArrearsOrBreachLabel(ground, RentArrearsOrBreachOfTenancy.BREACH_OF_TENANCY),
                    ground.getReason()));
            }
            if (!rows.isEmpty()) {
                return rows;
            }
        }
        return List.of(toClaimFormGround(ground));
    }

    private static ClaimFormGround parentChildGround(String nameAndNumber, String reason) {
        return ClaimFormGround.builder()
            .nameAndNumber(nameAndNumber)
            .reasonFreeText(reason)
            .hasReason(isPopulated(reason))
            .build();
    }

    private static boolean isRentArrearsOrBreachGround(ClaimGroundEntity ground) {
        return ground.getCategory() == ClaimGroundCategory.SECURE_OR_FLEXIBLE_DISCRETIONARY
            && SecureOrFlexibleDiscretionaryGrounds.RENT_ARREARS_OR_BREACH_OF_TENANCY.name().equals(ground.getCode());
    }

    // The s.160 parent ground itself is a checkbox toggle for the estate-management children; it is
    // shown via its prefixed children, so the bare parent row is suppressed from the claim form.
    private static boolean isEstateManagementParent(ClaimGroundEntity ground) {
        return (ground.getCategory() == ClaimGroundCategory.WALES_STANDARD_OTHER_DISCRETIONARY
                || ground.getCategory() == ClaimGroundCategory.WALES_SECURE_DISCRETIONARY)
            && DiscretionaryGroundWales.ESTATE_MANAGEMENT_GROUNDS_S160.name().equals(ground.getCode());
    }

    private static Optional<String> firstOtherGroundDescription(Collection<ClaimGroundEntity> grounds) {
        return grounds.stream()
            .filter(g -> "OTHER".equals(g.getCode()))
            .map(ClaimGroundEntity::getDescription)
            .filter(description -> isPopulated(description))
            .findFirst();
    }

    // The "Other" ground is identified by its code, not its category: both the assured and the
    // intro/demoted/other journeys store it as code "OTHER". Category names such as
    // INTRODUCTORY_DEMOTED_OTHER contain "OTHER" but are not the Other ground.
    private static boolean anyGroundIsOther(Collection<ClaimGroundEntity> grounds) {
        return anyGroundHasCode(grounds, "OTHER");
    }

    /**
     * The Wales ASB ground is identified by its {@code code}, not its category: both
     * WalesSecureClaimGroundService and WalesStandardClaimGroundService store
     * {@code ANTISOCIAL_BEHAVIOUR_S157} as the code under a non-ASB category.
     */
    private static boolean anyGroundHasCode(Collection<ClaimGroundEntity> grounds, String code) {
        if (grounds == null) {
            return false;
        }
        return grounds.stream().anyMatch(g -> code.equals(g.getCode()));
    }



    private static boolean isNoticeServedYes(NoticeOfPossessionEntity notice) {
        return notice != null && notice.getNoticeServed() == YesOrNo.YES;
    }

    private void mapCase(PcsCaseEntity pcsCase, ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        boolean isWales = isWalesClaim(pcsCase);
        payloadBuilder.isWales(isWales);
        payloadBuilder.isEngland(!isWales);
        AddressEntity propertyAddress = pcsCase.getPropertyAddress();
        payloadBuilder.propertyAddress(toClaimFormAddress(propertyAddress));
        if (propertyAddress != null) {
            payloadBuilder.hasPropertyAddressLine2(isPopulated(propertyAddress.getAddressLine2()));
            payloadBuilder.hasPropertyAddressLine3(isPopulated(propertyAddress.getAddressLine3()));
            payloadBuilder.hasPropertyCounty(isPopulated(propertyAddress.getCounty()));
        }
        payloadBuilder.referenceNumber(
            caseReferenceFormatter.formatCaseReferenceWithDashes(pcsCase.getCaseReference()));
    }

    private void mapClaim(ClaimEntity claim, ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        if (claim.getClaimSubmittedDate() != null) {
            payloadBuilder.submittedOn(formatUkDate(claim.getClaimSubmittedDate(), ukClock));
        }
        if (claim.getClaimIssuedDate() != null) {
            payloadBuilder.issueDateSealed(formatUkDate(claim.getClaimIssuedDate(), ukClock));
        }

        VerticalYesNo preActionFollowed = claim.getPreActionProtocolFollowed();
        payloadBuilder.preActionProtocolFollowedYesNo(toLabel(preActionFollowed));
        // Citizen claims are not asked it.
        payloadBuilder.showPreActionProtocolFollowed(preActionFollowed != null);
        String preActionReason = claim.getPreActionProtocolIncompleteExplanation();
        // Hide the "why not followed" row unless a reason exists (Wales doesn't capture one).
        payloadBuilder.showPreActionProtocolNotFollowedReason(isNo(preActionFollowed) && isPopulated(preActionReason));
        payloadBuilder.preActionProtocolNotFollowedReason(preActionReason);

        // Optional questions: hide the row entirely when unanswered instead of a blank value.
        payloadBuilder.showMediationAttempted(claim.getMediationAttempted() != null);
        payloadBuilder.mediationAttemptedYesNo(toLabel(claim.getMediationAttempted()));
        payloadBuilder.showSettlementAttempted(claim.getSettlementAttempted() != null);
        payloadBuilder.settlementAttemptedYesNo(toLabel(claim.getSettlementAttempted()));

        VerticalYesNo claimantCircumstances = claim.getClaimantCircumstancesProvided();
        payloadBuilder.hasClaimantCircsYesNo(toLabel(claimantCircumstances));
        payloadBuilder.showClaimantCircsFreeText(isYes(claimantCircumstances));
        payloadBuilder.claimantCircsFreeText(claim.getClaimantCircumstances());

        VerticalYesNo defendantCircumstances = claim.getDefendantCircumstancesProvided();
        payloadBuilder.hasDefendantCircsYesNo(toLabel(defendantCircumstances));
        payloadBuilder.showDefendantCircsFreeText(isYes(defendantCircumstances));
        payloadBuilder.defendantCircsFreeText(claim.getDefendantCircumstances());

        VerticalYesNo additionalReasonsProvided = claim.getAdditionalReasonsProvided();
        payloadBuilder.hasAdditionalReasonsYesNo(toLabel(additionalReasonsProvided));
        payloadBuilder.additionalReasonsProvided(isYes(additionalReasonsProvided));
        payloadBuilder.additionalReasonsFreeText(claim.getAdditionalReasons());

        payloadBuilder.hasUnderlesseeYesNo(toLabel(claim.getUnderlesseeOrMortgagee()));
        payloadBuilder.claimantIsExemptLandlord(toLabel(claim.getIsExemptLandlord()));
    }

    private void mapGrounds(Set<ClaimGroundEntity> allGrounds,
                            TenancyLicenceEntity tenancy,
                            ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        List<ClaimGroundEntity> grounds = groundsExcludingNoGroundsSentinel(allGrounds);
        if (grounds.isEmpty()) {
            // "No grounds" is not a selected ground — the journey has no checkbox for it, the claimant
            // just answers "no" to having grounds. So the grounds list stays empty and hidden; the
            // no-grounds reason rides whyClaimingPossessionGrounds (rendered as "(No grounds)") instead.
            payloadBuilder.grounds(Collections.emptyList());
            payloadBuilder.groundsWithReasons(Collections.emptyList());
            payloadBuilder.hasGroundsYesNo(groundsYesNoLabel(tenancy, VerticalYesNo.NO));
            payloadBuilder.showGroundsList(false);
            payloadBuilder.hasRentArrearsGround(false);
            payloadBuilder.hasAsbGround(false);
            payloadBuilder.hasOtherGround(false);
            payloadBuilder.isNoOrAbsoluteOrOtherGrounds(true);
            return;
        }

        List<ClaimFormGround> mapped = grounds.stream()
            .filter(g -> !isEstateManagementParent(g))
            .flatMap(g -> toClaimFormGrounds(g).stream())
            .toList();
        payloadBuilder.grounds(mapped);
        // The Absolute/Other intro grounds answer the general "Why are you claiming possession?"
        // question (D13), so they are excluded from the per-ground reason list to avoid duplication.
        // The estate-management parent (s.160) is represented via its prefixed children, so the bare
        // parent row is dropped here too.
        payloadBuilder.groundsWithReasons(grounds.stream()
            .filter(g -> !isWhyClaimingPossessionGround(g) && !isEstateManagementParent(g))
            .flatMap(g -> toClaimFormGrounds(g).stream())
            .filter(ClaimFormGround::isHasReason)
            .toList());
        payloadBuilder.hasGroundsYesNo(groundsYesNoLabel(tenancy, VerticalYesNo.YES));
        payloadBuilder.showGroundsList(true);

        boolean hasRentArrears = grounds.stream()
            .anyMatch(g -> Boolean.TRUE.equals(g.getIsRentArrears()));
        payloadBuilder.hasRentArrearsGround(hasRentArrears);

        boolean hasAsb = grounds.stream()
            .anyMatch(g -> g.getCategory() == ClaimGroundCategory.SECURE_OR_FLEXIBLE_ANTISOCIAL);
        payloadBuilder.hasAsbGround(hasAsb);

        boolean hasOther = anyGroundIsOther(grounds);
        payloadBuilder.hasOtherGround(hasOther);

        firstOtherGroundDescription(grounds).ifPresent(payloadBuilder::otherGroundsDescription);

        boolean hasAbsolute = anyGroundHasCode(grounds, "ABSOLUTE_GROUNDS");
        payloadBuilder.isNoOrAbsoluteOrOtherGrounds(hasAbsolute || hasOther);
    }

    private void mapNotice(NoticeOfPossessionEntity notice, boolean privateLandlordClaim,
                            ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        if (notice == null) {
            return;
        }
        VerticalYesNo noticeServedEnum = yesOrNoToVertical(notice.getNoticeServed());
        payloadBuilder.noticeServedYesNo(toLabel(noticeServedEnum));
        boolean notServed = isNo(noticeServedEnum);
        payloadBuilder.noticeNotServedDisplayed(notServed && isPopulated(notice.getNoticeStatement()));
        payloadBuilder.noticeServedYes(isYes(noticeServedEnum));

        LocalDate servedDate = notice.getServedDate();
        LocalTime servedTime = servedTime(notice);
        payloadBuilder.showNoticeServedOn(servedDate != null);
        payloadBuilder.noticeServedOn(formatLongDate(servedDate));
        payloadBuilder.showNoticeServedTime(servedTime != null);
        payloadBuilder.noticeServedTime(formatNoticeTime(servedTime));
        payloadBuilder.noticeNotServedReason(notice.getNoticeStatement());
        payloadBuilder.noticeType(notice.getNoticeType());

        NoticeServiceMethod method = notice.getServingMethod();
        payloadBuilder.methodOfService(method);
        if (method != null) {
            payloadBuilder.methodOfServiceLabel(method.getLabel());
        }

        routeNoticeDetailByMethod(method, notice.getNoticeDetails(), payloadBuilder);

        List<ClaimFormNoticeMethodRow> serviceMethods = noticeServiceMethodRows(notice);
        payloadBuilder.noticeServiceMethods(serviceMethods.isEmpty() ? null : serviceMethods);
        payloadBuilder.showNoticeServiceMethods(isYes(noticeServedEnum) && !serviceMethods.isEmpty());

        if (privateLandlordClaim) {
            mapNoticeUpload(notice, noticeServedEnum, payloadBuilder);
        } else {
            clearNoticeUploadFlags(payloadBuilder);
        }
    }

    private static List<ClaimFormNoticeMethodRow> noticeServiceMethodRows(NoticeOfPossessionEntity notice) {
        if (notice.getServiceMethods() == null) {
            return List.of();
        }
        return notice.getServiceMethods().stream()
            .filter(row -> row.getMethod() != null)
            .map(row -> ClaimFormNoticeMethodRow.builder()
                .methodLabel(row.getMethod().getLabel())
                .servedOn(formatLongDate(row.getServedDate()))
                .hasServedOn(row.getServedDate() != null)
                .details(row.getDetails())
                .hasDetails(isPopulated(row.getDetails()))
                .build())
            .toList();
    }

    private void mapNoticeUpload(NoticeOfPossessionEntity notice, VerticalYesNo noticeServed,
                                 ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        VerticalYesNo uploaded = yesOrNoToVertical(notice.getIsAbleToUploadDocument());
        payloadBuilder.showNoticeUploadQuestion(isYes(noticeServed) && uploaded != null);
        payloadBuilder.noticeUploadedYesNo(uploaded);
        payloadBuilder.noticeUploadedYes(isYes(uploaded));
        payloadBuilder.noticeUploadedNo(isNo(uploaded));
        payloadBuilder.noticeNotUploadedReason(isNo(uploaded) ? notice.getUnableToUploadReason() : null);
    }

    private static LocalTime servedTime(NoticeOfPossessionEntity notice) {
        return notice.getNoticeDateTime() != null ? notice.getNoticeDateTime().toLocalTime() : null;
    }

    private void routeNoticeDetailByMethod(NoticeServiceMethod method, String details,
                                           ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        if (method == null || details == null) {
            return;
        }
        switch (method) {
            case PERSONALLY_HANDED -> {
                payloadBuilder.noticeLeftWithName(details);
                payloadBuilder.showNoticeLeftWithName(isPopulated(details));
            }
            case EMAIL -> {
                payloadBuilder.noticeServedToEmail(details);
                payloadBuilder.showNoticeServedToEmail(isPopulated(details));
            }
            case OTHER_ELECTRONIC -> {
                payloadBuilder.noticeOtherElectronicDetails(details);
                payloadBuilder.showNoticeOtherElectronicDetails(isPopulated(details));
            }
            case OTHER -> {
                payloadBuilder.noticeOtherMeansDetails(details);
                payloadBuilder.showNoticeOtherMeansDetails(isPopulated(details));
            }
            default -> {
                // First-class post and delivered-to-permitted-place have no detail row.
            }
        }
    }

    // A social landlord's claim form does not print the "can you upload the notice?" answer, though it is recorded.
    private void clearNoticeUploadFlags(ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        payloadBuilder.showNoticeUploadQuestion(false);
        payloadBuilder.noticeUploadedYes(false);
        payloadBuilder.noticeUploadedNo(false);
    }

    private void mapTenancyLicence(TenancyLicenceEntity tenancy,
                                       ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        if (tenancy == null) {
            return;
        }
        if (tenancy.getType() != null) {
            payloadBuilder.isIntroDemotedOtherTenancy(INTRO_DEMOTED_OTHER_TYPES.contains(tenancy.getType()));
            payloadBuilder.isRegulatedTenancy(tenancy.getType() == CombinedLicenceType.REGULATED_TENANCY);
            payloadBuilder.isExcludedTenancy(tenancy.getType() == CombinedLicenceType.EXCLUDED_TENANCY);
            payloadBuilder.tenancyTypeLabel(formatTenancyLabel(tenancy));
        }
        payloadBuilder.tenancyStartDate(formatLongDate(tenancy.getStartDate()));
        payloadBuilder.showTenancyStartDate(tenancy.getStartDate() != null);
        VerticalYesNo tenancyUploaded = tenancy.getHasCopyOfTenancyLicence();
        payloadBuilder.tenancyUploadedYesNo(tenancyUploaded);
        payloadBuilder.tenancyUploadedYes(isYes(tenancyUploaded));
        payloadBuilder.tenancyUploadedNo(isNo(tenancyUploaded));
        payloadBuilder.tenancyNotUploadedReason(tenancy.getReasonsForNoTenancyLicence());
        payloadBuilder.rentAmount(formatGbp(tenancy.getRentAmount()));
        payloadBuilder.rentCalculatedDescription(formatRentFrequency(tenancy));
    }

    // Wales-only required documents (EPC, gas safety, EICR). The section itself is gated on isWales
    // via showRequiredDocumentsSection; England claims never capture these so the getters return null.
    private void mapRequiredDocuments(ClaimEntity claim,
                                      ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        // Show the "why not uploaded" row only when the claimant answered No AND gave a reason -
        // otherwise the bold question renders above an empty row (HDPI-6478). Mirrors the
        // isNo && isPopulated gating used for the pre-action-protocol reason above.
        VerticalYesNo epc = claim.getEnergyPerformanceCertificateProvided();
        String epcReason = claim.getNoEnergyPerformanceCertificateReason();
        payloadBuilder.epcUploadedYesNo(toLabel(epc));
        payloadBuilder.showEpcNotUploadedReason(isNo(epc) && isPopulated(epcReason));
        payloadBuilder.epcNotUploadedReason(epcReason);

        VerticalYesNo gas = claim.getGasSafetyReportProvided();
        String gasReason = claim.getNoGasSafetyReportReason();
        payloadBuilder.gasSafetyUploadedYesNo(toLabel(gas));
        payloadBuilder.showGasSafetyNotUploadedReason(isNo(gas) && isPopulated(gasReason));
        payloadBuilder.gasSafetyNotUploadedReason(gasReason);

        VerticalYesNo eicr = claim.getElectricalInstallationConditionProvided();
        String eicrReason = claim.getNoElectricalInstallationConditionReason();
        payloadBuilder.eicrUploadedYesNo(toLabel(eicr));
        payloadBuilder.showEicrNotUploadedReason(isNo(eicr) && isPopulated(eicrReason));
        payloadBuilder.eicrNotUploadedReason(eicrReason);
    }

    private void mapRentArrears(RentArrearsEntity rent,
                            ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        if (rent == null) {
            return;
        }
        payloadBuilder.rentArrearsTotal(formatGbp(rent.getTotalRentArrears()));
        VerticalYesNo judgmentEnum = rent.getArrearsJudgmentWanted();
        payloadBuilder.judgmentRequestedYesNo(toLabel(judgmentEnum));
        VerticalYesNo prevStepsEnum = rent.getRecoveryAttempted();
        payloadBuilder.hasPreviousStepsYesNo(toLabel(prevStepsEnum));
        payloadBuilder.showPreviousStepsFreeText(isYes(prevStepsEnum));
        payloadBuilder.previousStepsFreeText(rent.getRecoveryAttemptDetails());

        payloadBuilder.arrearsAtNoticeDate(formatGbp(rent.getArrearsAtNoticeDate()));
        payloadBuilder.showArrearsAtNoticeDate(rent.getArrearsAtNoticeDate() != null);
        payloadBuilder.currentArrearsDate(formatLongDate(rent.getTotalRentArrearsDate()));
        payloadBuilder.showCurrentArrearsDate(rent.getTotalRentArrearsDate() != null);
        CitizenClaimRentProofType proofType = rent.getProofType();
        payloadBuilder.rentProofTypeLabel(proofType != null ? proofType.getLabel() : null);
        payloadBuilder.showRentProofType(proofType != null);
    }

    private void mapAsbProhibitedConduct(AsbProhibitedConductEntity asb,
                                             ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        if (asb == null) {
            return;
        }
        mapAsbDetails(asb, payloadBuilder);
        mapPcscDetails(asb, payloadBuilder);
    }

    private void mapAsbDetails(AsbProhibitedConductEntity asb,
                               ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        VerticalYesNo asbEnum = asb.getAntisocialBehaviour();
        payloadBuilder.asbAllegedYesNo(toLabel(asbEnum));
        // Hide the Yes/No row when unanswered, matching the null-gate on the sibling rows below.
        payloadBuilder.showAsbAlleged(asbEnum != null);
        payloadBuilder.showAsbDetails(isYes(asbEnum));
        payloadBuilder.asbDetailsFreeText(asb.getAntisocialBehaviourDetails());

        VerticalYesNo illegalUseEnum = asb.getIllegalPurposes();
        payloadBuilder.illegalUseAllegedYesNo(toLabel(illegalUseEnum));
        payloadBuilder.showIllegalUseDetails(isYes(illegalUseEnum));
        payloadBuilder.illegalUseDetailsFreeText(asb.getIllegalPurposesDetails());

        VerticalYesNo otherProhibitedEnum = asb.getOtherProhibitedConduct();
        payloadBuilder.otherProhibitedAllegedYesNo(toLabel(otherProhibitedEnum));
        payloadBuilder.showOtherProhibitedDetails(isYes(otherProhibitedEnum));
        payloadBuilder.otherProhibitedDetailsFreeText(asb.getOtherProhibitedConductDetails());
    }

    // PCSC (Wales) is captured on the same entity as ASB. Its outer section gate (showPcscSection)
    // lives in mapClaimDetailsShowFlags, which is where the country is known.
    private void mapPcscDetails(AsbProhibitedConductEntity asb,
                                ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        VerticalYesNo pcscEnum = asb.getClaimingStandardContract();
        payloadBuilder.isPcscYesNo(toLabel(pcscEnum));
        payloadBuilder.showPcscDetails(isYes(pcscEnum));
        payloadBuilder.pcscReasonFreeText(asb.getClaimingStandardContractDetails());

        VerticalYesNo pcscTermsEnum = asb.getPeriodicContractAgreed();
        payloadBuilder.pcscTermsAgreedYesNo(toLabel(pcscTermsEnum));
        payloadBuilder.showPcscTermsFreeText(isYes(pcscTermsEnum));
        payloadBuilder.pcscTermsFreeText(asb.getPeriodicContractDetails());
    }

    private void mapPossessionAlternatives(PossessionAlternativesEntity alternatives,
                                               ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        if (alternatives == null) {
            return;
        }
        // Optional Y/N: the row is hidden if unanswered; the follow-up rows show only on "Yes".
        VerticalYesNo demotionClaimed = yesOrNoToVertical(alternatives.getDotRequested());
        payloadBuilder.showIsDemotionClaim(demotionClaimed != null);
        payloadBuilder.isDemotionClaimYesNo(toLabel(demotionClaimed));
        payloadBuilder.showDemotionDetails(isYes(demotionClaimed));
        if (alternatives.getDotHousingActSection() != null) {
            payloadBuilder.demotionHousingActSection(alternatives.getDotHousingActSection().getLabel());
        }
        VerticalYesNo demotionTermsServed = yesOrNoToVertical(alternatives.getDotStatementServed());
        payloadBuilder.hasServedDemotionTermsYesNo(toLabel(demotionTermsServed));
        payloadBuilder.showDemotionTermsFreeText(isYes(demotionTermsServed));
        payloadBuilder.demotionTermsFreeText(alternatives.getDotStatementDetails());
        payloadBuilder.demotionReasonsFreeText(alternatives.getDotReason());

        VerticalYesNo suspensionClaimed = yesOrNoToVertical(alternatives.getSuspensionOfRTB());
        payloadBuilder.showIsSuspensionClaim(suspensionClaimed != null);
        payloadBuilder.isSuspensionClaimYesNo(toLabel(suspensionClaimed));
        payloadBuilder.showSuspensionDetails(isYes(suspensionClaimed));
        if (alternatives.getSuspensionOfRTBHousingActSection() != null) {
            payloadBuilder.suspensionHousingActSection(alternatives.getSuspensionOfRTBHousingActSection().getLabel());
        }
        payloadBuilder.suspensionReasonsFreeText(alternatives.getSuspensionOfRTBReason());
    }

    private void mapStatementOfTruth(StatementOfTruthEntity sot,
                                         ClaimFormPayload.ClaimFormPayloadBuilder payloadBuilder) {
        if (sot == null) {
            return;
        }
        boolean legalRep = sot.getCompletedBy() == StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE;
        payloadBuilder.signedByLegalRep(legalRep);
        payloadBuilder.signedByClaimant(!legalRep);
        payloadBuilder.sotFullName(sot.getFullName());
        // Firm name is not shown this release: the value is populated but the template row is removed.
        payloadBuilder.sotFirmName(sot.getFirmName());
        payloadBuilder.sotPositionHeld(sot.getPositionHeld());
    }

    private List<PartyEntity> partiesByRole(ClaimEntity claim, PartyRole role) {
        return PartyDisplayMapper.partiesByRole(claim, role);
    }

    private boolean showExemptLandlordQuestion() {
        return !featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4);
    }

}

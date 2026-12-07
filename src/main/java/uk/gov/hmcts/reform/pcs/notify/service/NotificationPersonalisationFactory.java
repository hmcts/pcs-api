package uk.gov.hmcts.reform.pcs.notify.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantInformation;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimDefendant;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimantKind;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.Party;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.DefendantResponseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.form.PartyDisplayMapper;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentSuccessPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentSuccessPersonalisationLegalRep;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.OrderIssuedPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.OrganisationBasePersonalisation;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressFormatter;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.BasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.ClaimantBasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CounterclaimPaymentRequiredPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.NoticeOfChangeCompleteLegalRepPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.HearingNoticePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.NoticeOfChangeCompletedPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.NoticeOfChangeNoLongerRepresentingPersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.ClaimBasePersonalisation;
import uk.gov.hmcts.reform.pcs.notify.template.personalisation.CitizenClaimSavedForLaterPersonalisation;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.ArrayList;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationPersonalisationFactory {

    private final PartyService partyService;
    private final AddressFormatter addressFormatter;
    private final AddressMapper addressMapper;
    private final CaseNameFormatter caseNameFormatter;
    private final FeatureToggleService featureToggleService;

    @Value("${notify.links.frontend-url}")
    private String frontendUrl;

    @Value("${notify.links.manage-case-url}")
    private String manageCaseUrl;

    public ClaimBasePersonalisation forDefendant(DefendantResponseEntity defendantResponse) {
        PartyEntity defendant = defendantResponse.getParty();

        return ClaimBasePersonalisation.builder()
            .base(buildPersonalisation(defendant, defendantResponse.getPcsCase()))
            .nextStepUrl(release14Enabled() ? frontendUrl + "/claims" : "")
            .build();
    }

    public ClaimBasePersonalisation forClaimant(ClaimEntity claim) {
        String nextStepUrl = manageCaseTabUrl(claim.getPcsCase().getCaseReference().toString(), "Case%20Parties");

        return ClaimBasePersonalisation.builder()
            .base(buildPersonalisation(
                    partyService.getPrimaryClaimantPartyEntity(claim.getPcsCase()),
                    claim.getPcsCase()))
            .nextStepUrl(release14Enabled() ? nextStepUrl : "")
            .build();
    }

    public ClaimantBasePersonalisation forClaimant(long caseReference, PCSCase pcsCase) {
        String toLineClaimantName = getClaimantName(pcsCase.getClaimantInformation());
        String claimantNameUpper = toLineClaimantName.toUpperCase(Locale.ROOT);

        DefendantDetails primaryDefendantDetails = pcsCase.getDefendant1();

        boolean isNameKnown = primaryDefendantDetails.getNameKnown() != null
            && primaryDefendantDetails.getNameKnown().toBoolean();
        String primaryDefendantName = getDefendantName(
            isNameKnown,
            primaryDefendantDetails.getFirstName(),
            primaryDefendantDetails.getLastName()
        );

        String nextStepUrl = manageCaseTabUrl(Long.toString(caseReference), "Next%20steps");

        return ClaimantBasePersonalisation.builder()
            .toLineClaimantName(toLineClaimantName)
            .caseNumber(formatCaseReference(Long.toString(caseReference)))
            .caseName(release14Enabled() ? getFormattedDraftCaseName(pcsCase, toLineClaimantName) : "")
            .claimantName(claimantNameUpper)
            .primaryDefendantName(primaryDefendantName)
            .nextStepUrl(release14Enabled() ? nextStepUrl : "")
            .build();
    }

    /**
     * The personalisation for the email telling a citizen claimant their draft claim is saved. They are addressed by
     * the claimant name they gave, or by their account's name until they give one. The case is named after them and
     * the defendants they have added, as a legal representative's draft is, so with none yet it is against persons
     * unknown.
     */
    public CitizenClaimSavedForLaterPersonalisation forCitizenClaimSavedForLater(long caseReference,
                                                                               CitizenPossessionClaim claim,
                                                                               UserInfo user) {
        String claimantName = Optional.ofNullable(citizenClaimantName(claim.getClaimant()))
            .orElseGet(() -> accountName(user));
        List<Party> defendants = Optional.ofNullable(claim.getDefendants()).orElse(List.of()).stream()
            .map(ListValue::getValue)
            .filter(Objects::nonNull)
            .map(NotificationPersonalisationFactory::toCitizenDraftParty)
            .toList();

        return CitizenClaimSavedForLaterPersonalisation.builder()
            .toLineClaimantName(claimantName)
            .caseNumber(formatCaseReference(Long.toString(caseReference)))
            .caseName(caseNameFormatter.formatCaseName(
                List.of(Party.builder().orgName(claimantName).build()), defendants))
            .build();
    }

    private static String citizenClaimantName(CitizenClaimantDetails claimant) {
        if (claimant == null) {
            return null;
        }
        String name = claimant.getIndividualOrOrganisation() == CitizenClaimantKind.ORGANISATION
            ? StringUtils.trimToEmpty(claimant.getOrganisationName())
            : joinNames(claimant.getFirstName(), claimant.getLastName());
        return name.isEmpty() ? null : name;
    }

    private static String accountName(UserInfo user) {
        if (user == null) {
            return "";
        }
        String name = joinNames(user.getGivenName(), user.getFamilyName());
        return name.isEmpty() ? StringUtils.trimToEmpty(user.getName()) : name;
    }

    private static String joinNames(String firstName, String lastName) {
        return Stream.of(firstName, lastName)
            .map(StringUtils::trimToNull)
            .filter(Objects::nonNull)
            .collect(Collectors.joining(" "));
    }

    private static Party toCitizenDraftParty(CitizenClaimDefendant defendant) {
        boolean named = defendant.getNameKnown() == VerticalYesNo.YES
            && StringUtils.isNotBlank(defendant.getFirstName())
            && StringUtils.isNotBlank(defendant.getLastName());
        return Party.builder()
            .firstName(defendant.getFirstName())
            .lastName(defendant.getLastName())
            .nameKnown(named ? VerticalYesNo.YES : VerticalYesNo.NO)
            .build();
    }

    public BasePersonalisation forParty(PartyEntity partyEntity, PcsCaseEntity pcsCaseEntity) {
        return buildPersonalisation(partyEntity, pcsCaseEntity);
    }

    public OrganisationBasePersonalisation forOrganisation(
        OrganisationEntity organisationEntity, PcsCaseEntity pcsCaseEntity) {
        return buildPersonalisation(pcsCaseEntity, organisationEntity);
    }

    public CounterclaimPaymentSuccessPersonalisation counterclaimSuccess(DefendantResponseEntity defendantResponse,
                                                                         String paymentReference) {
        return CounterclaimPaymentSuccessPersonalisation.builder()
            .base(forDefendant(defendantResponse))
            .paymentReferenceNumber(paymentReference)
            .build();
    }

    public CounterclaimPaymentRequiredPersonalisation counterclaimPaymentRequired(
        OrganisationEntity organisationEntity, PcsCaseEntity pcsCaseEntity
    ) {
        String caseReference = pcsCaseEntity.getCaseReference().toString();
        String paymentUrl = release14Enabled()
            ? manageCaseTabUrl(caseReference, "Service%20Request")
            : String.format("%s/case/%s/respond-to-claim/counter-claim-application-fee-amount",
                            frontendUrl, caseReference);

        return CounterclaimPaymentRequiredPersonalisation.builder()
            .base(forOrganisation(organisationEntity, pcsCaseEntity))
            .paymentUrl(paymentUrl)
            .build();
    }

    public CounterclaimPaymentRequiredPersonalisation counterclaimPaymentRequired(
        DefendantResponseEntity defendantResponse
    ) {
        String paymentUrl = release14Enabled()
            ? (frontendUrl + "/claims")
            : String.format("%s/case/%s/respond-to-claim/counter-claim-application-fee-amount",
                            frontendUrl, defendantResponse.getPcsCase().getCaseReference().toString());

        return CounterclaimPaymentRequiredPersonalisation.builder()
            .base(forDefendant(defendantResponse))
            .paymentUrl(paymentUrl)
            .build();
    }

    public CounterclaimPaymentSuccessPersonalisationLegalRep counterclaimSuccessOrganisation(
        DefendantResponseEntity defendantResponse, String paymentReference,
        OrganisationEntity legalRepresentativeOrganisationEntity
    ) {

        return  CounterclaimPaymentSuccessPersonalisationLegalRep.builder()
            .base(buildPersonalisation(defendantResponse.getPcsCase(),legalRepresentativeOrganisationEntity))
            .paymentReferenceNumber(paymentReference)
            .build();
    }

    private OrganisationBasePersonalisation buildPersonalisation(
        PcsCaseEntity pcsCaseEntity,
        OrganisationEntity organisationEntity
    ) {
        PartyEntity primaryClaimant = partyService.getPrimaryClaimantPartyEntity(pcsCaseEntity);
        PartyEntity primaryDefendant = partyService.getPrimaryDefendantPartyEntity(pcsCaseEntity);

        String claimantName = getClaimantName(primaryClaimant);
        String primaryDefendantName = getPrimaryDefendantName(primaryDefendant);

        return OrganisationBasePersonalisation.builder()
            .organisationName(organisationEntity.getOrganisationName())
            .caseNumber(formatCaseReference(pcsCaseEntity.getCaseReference().toString()))
            .caseName(release14Enabled() ? getFormattedCaseName(pcsCaseEntity) : "")
            .claimantName(claimantName)
            .primaryDefendantName(primaryDefendantName)
            .build();
    }

    private BasePersonalisation buildPersonalisation(
        PartyEntity emailRecipient,
        PcsCaseEntity pcsCaseEntity
    ) {
        return buildPersonalisation(
            emailRecipient.getFirstName() != null ? emailRecipient.getFirstName() : emailRecipient.getOrgName(),
            Objects.toString(emailRecipient.getLastName(), ""),
            pcsCaseEntity
        );
    }

    private BasePersonalisation buildPersonalisation(
        String recipientFirstName,
        String recipientLastName,
        PcsCaseEntity pcsCaseEntity
    ) {
        PartyEntity primaryClaimant = partyService.getPrimaryClaimantPartyEntity(pcsCaseEntity);
        PartyEntity primaryDefendant = partyService.getPrimaryDefendantPartyEntity(pcsCaseEntity);

        String claimantName = primaryClaimant.getOrgName() != null
            ? primaryClaimant.getOrgName().toUpperCase(Locale.ROOT)
            : formatNameUpperForNotification(primaryClaimant.getFirstName(), primaryClaimant.getLastName());

        String primaryDefendantName = getDefendantName(
            primaryDefendant.getNameKnown() != null && primaryDefendant.getNameKnown().toBoolean(),
            primaryDefendant.getFirstName(),
            primaryDefendant.getLastName());

        return BasePersonalisation.builder()
            .firstName(recipientFirstName)
            .lastName(recipientLastName)
            .caseNumber(formatCaseReference(pcsCaseEntity.getCaseReference().toString()))
            .caseName(release14Enabled() ? getFormattedCaseName(pcsCaseEntity) : "")
            .claimantName(claimantName)
            .primaryDefendantName(primaryDefendantName)
            .build();
    }

    /**
     * The personalisation for a hearing notice email. A party emailed directly is addressed by name, or by
     * organisation name; one emailed through their legal representative is addressed by the firm's name.
     */
    public HearingNoticePersonalisation hearingNotice(PcsCaseEntity pcsCaseEntity, PartyEntity recipient,
                                                      OrganisationEntity legalRepresentative) {
        BasePersonalisation base = legalRepresentative != null
            ? buildPersonalisation(Objects.toString(legalRepresentative.getOrganisationName(), ""), "", pcsCaseEntity)
            : buildPersonalisation(
                Objects.toString(recipient.getFirstName() != null ? recipient.getFirstName() : recipient.getOrgName(),
                    ""),
                Objects.toString(recipient.getLastName(), ""),
                pcsCaseEntity);
        return HearingNoticePersonalisation.builder()
            .base(base)
            .loginUrl(frontendUrl)
            .build();
    }

    /** An issued order's email to a party: the standard greeting and case details, and a link to the case. */
    public OrderIssuedPersonalisation orderIssued(PartyEntity recipient, PcsCaseEntity pcsCaseEntity) {
        return OrderIssuedPersonalisation.builder()
            .base(buildPersonalisation(recipient, pcsCaseEntity))
            .loginUrl(frontendUrl)
            .build();
    }

    /** An issued order's email to a party's legal representative, addressed to the firm. */
    public OrderIssuedPersonalisation orderIssued(OrganisationEntity legalRepresentativeOrganisation,
                                                  PcsCaseEntity pcsCaseEntity) {
        return OrderIssuedPersonalisation.builder()
            .base(buildPersonalisation(
                Objects.toString(legalRepresentativeOrganisation.getOrganisationName(), ""), "", pcsCaseEntity))
            .loginUrl(frontendUrl)
            .build();
    }

    public NoticeOfChangeCompletedPersonalisation noticeOfChangeCompleted(PartyEntity partyEntity,
                                                                         PcsCaseEntity pcsCaseEntity) {

        return NoticeOfChangeCompletedPersonalisation.builder()
            .base(buildPersonalisation(partyEntity, pcsCaseEntity))
            .address(formatPropertyAddress(pcsCaseEntity))
            .build();
    }

    public NoticeOfChangeNoLongerRepresentingPersonalisation noticeOfChangeNoLongerRepresenting(
        OrganisationEntity legalRepresentativeOrganisation,
        PcsCaseEntity pcsCaseEntity
    ) {
        String organisationName = legalRepresentativeOrganisation.getOrganisationName();

        return NoticeOfChangeNoLongerRepresentingPersonalisation.builder()
            .base(buildPersonalisation("", "", pcsCaseEntity))
            .organisationName(organisationName != null ? organisationName : "")
            .build();
    }

    public NoticeOfChangeCompleteLegalRepPersonalisation noticeOfChangeCompleteLegalRep(
        OrganisationEntity legalRepresentativeOrganisation,
        PartyEntity representedDefendant
    ) {
        String organisationName = legalRepresentativeOrganisation.getOrganisationName();

        return NoticeOfChangeCompleteLegalRepPersonalisation.builder()
            .base(buildPersonalisation("", "", representedDefendant.getPcsCase()))
            .organisationName(organisationName != null ? organisationName : "")
            .partyName(getDefendantName(
                representedDefendant.getNameKnown() != null && representedDefendant.getNameKnown().toBoolean(),
                representedDefendant.getFirstName(),
                representedDefendant.getLastName()))
            .build();
    }

    private String formatPropertyAddress(PcsCaseEntity pcsCaseEntity) {
        AddressEntity propertyAddress = pcsCaseEntity.getPropertyAddress();

        if (propertyAddress == null) {
            return "";
        }

        return addressFormatter.formatFullAddressWithoutCountry(
            addressMapper.toAddressUK(propertyAddress),
            AddressFormatter.COMMA_DELIMITER
        );
    }

    private String getClaimantName(PartyEntity primaryClaimant) {
        return primaryClaimant.getOrgName() != null
            ? primaryClaimant.getOrgName().toUpperCase(Locale.ROOT)
            : formatNameUpperForNotification(primaryClaimant.getFirstName(), primaryClaimant.getLastName());
    }

    private static String getClaimantName(ClaimantInformation claimantInformation) {
        VerticalYesNo isClaimantNameOverridden = claimantInformation.getIsClaimantNameCorrect();
        return isClaimantNameOverridden == null || isClaimantNameOverridden.toBoolean()
            ? claimantInformation.getClaimantName()
            : claimantInformation.getOverriddenClaimantName();
    }

    private static String getDefendantName(boolean isNameKnown, String firstName, String lastName) {
        return isNameKnown && firstName != null && lastName != null
            ? formatNameUpperForNotification(firstName, lastName)
            : "PERSONS UNKNOWN";
    }

    private String getPrimaryDefendantName(PartyEntity primaryDefendant) {
        return getDefendantName(
            primaryDefendant.getNameKnown() != null && primaryDefendant.getNameKnown().toBoolean(),
            primaryDefendant.getFirstName(),
            primaryDefendant.getLastName()
        );
    }

    private static String formatNameUpperForNotification(String firstName, String lastName) {
        return (firstName + " " + lastName).toUpperCase(Locale.ROOT);
    }

    public static String formatCaseReference(String caseReference) {
        if (caseReference == null) {
            return null;
        }

        return caseReference.replaceAll("(.{4})(?!$)", "$1-");
    }

    public String getFormattedDraftCaseName(PCSCase pcsCase, String claimantName) {
        List<Party> claimant = List.of(Party.builder().orgName(claimantName).build());
        List<Party> defendants = new ArrayList<>();
        defendants.add(toDraftParty(pcsCase.getDefendant1()));
        if (pcsCase.getAddAnotherDefendant() == VerticalYesNo.YES && pcsCase.getAdditionalDefendants() != null) {
            pcsCase.getAdditionalDefendants().forEach(defendant ->
                defendants.add(toDraftParty(defendant.getValue())));
        }
        return caseNameFormatter.formatCaseName(claimant, defendants);
    }

    private static Party toDraftParty(DefendantDetails defendant) {
        return Party.builder()
            .firstName(defendant.getFirstName())
            .lastName(defendant.getLastName())
            .nameKnown(defendant.getFirstName() == null || defendant.getLastName() == null
                           ? VerticalYesNo.NO : defendant.getNameKnown())
            .build();
    }

    public String getFormattedCaseName(PcsCaseEntity pcsCaseEntity) {
        ClaimEntity claim = pcsCaseEntity.getClaims().getFirst();

        List<Party> claimants = PartyDisplayMapper.partiesByRole(claim, PartyRole.CLAIMANT).stream()
            .map(PartyDisplayMapper::toDomainParty).toList();
        List<Party> defendants = PartyDisplayMapper.partiesByRole(claim, PartyRole.DEFENDANT).stream()
            .map(PartyDisplayMapper::toDomainParty).toList();

        return caseNameFormatter.formatCaseName(claimants, defendants);
    }

    private String manageCaseTabUrl(String caseReference, String tab) {
        return String.format("%s/cases/case-details/PCS/PCS/%s#%s", manageCaseUrl, caseReference, tab);
    }

    private boolean release14Enabled() {
        return featureToggleService.isEnabled(FeatureFlag.RELEASE_1_DOT_4);
    }
}

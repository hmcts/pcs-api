package uk.gov.hmcts.reform.pcs.hearings.notice;

import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyContactDetailsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.ClaimPartyOrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.legalrepresentative.OrganisationEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;

import java.util.UUID;

/** Builds the case, parties and flags the New Hearing Notice tests need. */
final class NewHearingNoticeTestData {

    static final long CASE_REFERENCE = 1234567812345678L;

    private NewHearingNoticeTestData() {
    }

    static PcsCaseEntity caseWithClaim() {
        PcsCaseEntity pcsCase = PcsCaseEntity.builder().id(UUID.randomUUID()).caseReference(CASE_REFERENCE).build();
        pcsCase.addClaim(ClaimEntity.builder().build());
        return pcsCase;
    }

    static PartyEntity person(String firstName, String lastName, String email, boolean prefersEmail) {
        return PartyEntity.builder()
            .id(UUID.randomUUID())
            .firstName(firstName)
            .lastName(lastName)
            .emailAddress(email)
            .contactPreferences(ContactPreferencesEntity.builder()
                                    .contactByEmail(prefersEmail ? VerticalYesNo.YES : VerticalYesNo.NO)
                                    .build())
            .address(AddressEntity.builder().addressLine1("1 Street").postTown("Town").postcode("AB1 2CD").build())
            .build();
    }

    static CasePartyFlagEntity flag(PartyEntity party, String code, String status, String paths) {
        CasePartyFlagEntity flag = CasePartyFlagEntity.builder().party(party).build();
        flag.setFlagRefData(FlagRefDataEntity.builder().flagCode(code).build());
        flag.setDefaultStatus(status);
        flag.setPaths(paths);
        party.getDefendantFlags().add(flag);
        return flag;
    }

    static OrganisationEntity representBy(PcsCaseEntity pcsCase, PartyEntity party, String organisationName,
                                          String email, String contactReference) {
        OrganisationEntity organisation = OrganisationEntity.builder().organisationName(organisationName).build();
        organisation.getClaimPartyContactDetails().add(ClaimPartyContactDetailsEntity.builder()
            .pcsCase(pcsCase)
            .organisation(organisation)
            .emailAddress(email)
            .contactReference(contactReference)
            .build());
        party.getClaimPartyOrganisationList().add(ClaimPartyOrganisationEntity.builder()
            .party(party)
            .organisation(organisation)
            .active(YesOrNo.YES)
            .build());
        return organisation;
    }
}

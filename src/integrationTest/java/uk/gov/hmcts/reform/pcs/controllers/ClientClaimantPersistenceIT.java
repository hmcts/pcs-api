package uk.gov.hmcts.reform.pcs.controllers;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.AdditionalClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantContactPreferences;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClientClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.DefendantDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.PrivateLandlordClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.doReturn;

@PcsCcdEventTest
@DisplayName("A client claimant keeps its registered address apart from the address for service")
class ClientClaimantPersistenceIT extends AbstractPostgresContainerIT {

    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private PartyService partyService;
    @Autowired
    private PlatformTransactionManager transactionManager;
    @Autowired
    private OrganisationService organisationService;

    @Test
    void storesWhoTheClaimIsForAndBothAddresses() {
        PcsCaseEntity caseEntity = new PcsCaseEntity();
        caseEntity.setCaseReference(1781000000000071L);

        ClaimEntity claim = ClaimEntity.builder().claimMadeFor(ClaimMadeFor.A_CLIENT).build();
        caseEntity.addClaim(claim);

        PartyEntity claimant = new PartyEntity();
        claimant.setFirstName("Jo");
        claimant.setLastName("Smith");
        claimant.setAddress(address("1 Firm Street", "SW1A 1AA"));
        claimant.setRegisteredAddress(address("2 Client Street", "SW1A 2AA"));
        caseEntity.addParty(claimant);
        claim.addParty(claimant, PartyRole.CLAIMANT);

        PcsCaseEntity saved = pcsCaseRepository.saveAndFlush(caseEntity);
        PartyEntity savedClaimant = saved.getParties().iterator().next();

        Map<String, Object> row = jdbcTemplate.queryForMap(
            "SELECT s.address_line1 AS service, r.address_line1 AS registered FROM party p"
                + " JOIN address s ON s.id = p.address_id"
                + " JOIN address r ON r.id = p.registered_address_id WHERE p.id = ?",
            savedClaimant.getId());
        assertThat(row).containsEntry("service", "1 Firm Street").containsEntry("registered", "2 Client Street");

        String claimMadeFor = jdbcTemplate.queryForObject(
            "SELECT claim_made_for FROM claim WHERE case_id = ?", String.class, saved.getId());
        assertThat(claimMadeFor).isEqualTo("A_CLIENT");
    }

    @Test
    void submitsAClientClaimWithoutClaimantInformation() {
        doReturn(OrganisationDetailsResponse.builder()
                     .organisationIdentifier("ORG1")
                     .organisationProfileIds(List.of("SOLICITOR_PROFILE"))
                     .name("Firm LLP")
                     .build())
            .when(organisationService).getOrganisationDetailsForCurrentUser();

        PcsCaseEntity newCase = new PcsCaseEntity();
        newCase.setCaseReference(1781000000000072L);
        newCase.addClaim(ClaimEntity.builder().claimMadeFor(ClaimMadeFor.A_CLIENT).build());
        pcsCaseRepository.saveAndFlush(newCase);

        PCSCase pcsCase = PCSCase.builder()
            .claimMadeFor(ClaimMadeFor.A_CLIENT)
            .claimantInformation(null)
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .clientClaimantDetails(ClientClaimantDetails.builder()
                .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                .firstName("Jo")
                .lastName("Smith")
                .registeredAddress(AddressUK.builder().addressLine1("2 Client Street").postTown("London")
                    .postCode("SW1A 2AA").build())
                .build()).build())
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                .organisationAddress(AddressUK.builder().addressLine1("1 Firm Street").postTown("London")
                    .postCode("SW1A 1AA").build())
                .claimantContactEmail("firm@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build())
            .defendant1(DefendantDetails.builder().nameKnown(VerticalYesNo.NO).build())
            .build();

        PartyEntity claimant = new TransactionTemplate(transactionManager).execute(status -> {
            PcsCaseEntity caseEntity = pcsCaseRepository.findByCaseReference(1781000000000072L).orElseThrow();
            ClaimEntity claim = caseEntity.getClaims().getFirst();
            partyService.createAllParties(pcsCase, caseEntity, claim);
            pcsCaseRepository.flush();
            PartyEntity created = partyService.getPrimaryClaimantPartyEntity(caseEntity);
            created.getAddress().getAddressLine1();
            created.getRegisteredAddress().getAddressLine1();
            return created;
        });
        assertThat(claimant.getFirstName()).isEqualTo("Jo");
        assertThat(claimant.getLastName()).isEqualTo("Smith");
        assertThat(claimant.getOrgName()).isNull();
        assertThat(claimant.getOrganisationId()).isEqualTo("ORG1");
        assertThat(claimant.getRegisteredAddress().getAddressLine1()).isEqualTo("2 Client Street");
        assertThat(claimant.getAddress().getAddressLine1()).isEqualTo("1 Firm Street");

        UUID caseId = pcsCaseRepository.findByCaseReference(1781000000000072L).orElseThrow().getId();
        assertThat(jdbcTemplate.queryForObject(
            "SELECT legal_rep_organisation_name FROM claim WHERE case_id = ?", String.class, caseId))
            .isEqualTo("Firm LLP");
    }

    @Test
    void submitsAPrivateLandlordClientClaimWithOtherClaimants() {
        doReturn(OrganisationDetailsResponse.builder()
                     .organisationIdentifier("ORG1")
                     .organisationProfileIds(List.of("SOLICITOR_PROFILE"))
                     .name("Firm LLP")
                     .build())
            .when(organisationService).getOrganisationDetailsForCurrentUser();

        long caseReference = 1781000000000073L;
        PcsCaseEntity newCase = new PcsCaseEntity();
        newCase.setCaseReference(caseReference);
        newCase.addClaim(ClaimEntity.builder().claimMadeFor(ClaimMadeFor.A_CLIENT).build());
        pcsCaseRepository.saveAndFlush(newCase);

        PCSCase pcsCase = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .claimMadeFor(ClaimMadeFor.A_CLIENT)
            .privateLandlordClaim(PrivateLandlordClaim.builder()
                .clientClaimantDetails(ClientClaimantDetails.builder()
                .clientClaimantType(ClientClaimantType.INDIVIDUAL)
                .firstName("Jo")
                .lastName("Smith")
                .registeredAddress(addressUk("2 Client Street", "SW1A 2AA"))
                .build())
                .hasAdditionalClaimants(VerticalYesNo.YES)
                .additionalClaimants(List.of(
                    ListValue.<AdditionalClaimantDetails>builder().value(AdditionalClaimantDetails.builder()
                        .claimantType(AdditionalClaimantType.INDIVIDUAL).firstName("Pat").lastName("Jones")
                        .address(addressUk("3 Co-owner Road", "SW1A 3AA")).build()).build(),
                    ListValue.<AdditionalClaimantDetails>builder().value(AdditionalClaimantDetails.builder()
                        .claimantType(AdditionalClaimantType.ORGANISATION).organisationName("Acme Lettings Ltd")
                        .address(addressUk("4 Company Road", "SW1A 4AA")).build()).build()))
                .build())
            .claimantContactPreferences(ClaimantContactPreferences.builder()
                .organisationAddress(addressUk("1 Firm Street", "SW1A 1AA"))
                .claimantContactEmail("firm@test.com")
                .claimantProvidePhoneNumber(VerticalYesNo.NO)
                .build())
            .defendant1(DefendantDetails.builder().nameKnown(VerticalYesNo.NO).build())
            .build();

        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            PcsCaseEntity caseEntity = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow();
            partyService.createAllParties(pcsCase, caseEntity, caseEntity.getClaims().getFirst());
            pcsCaseRepository.flush();
        });

        UUID caseId = pcsCaseRepository.findByCaseReference(caseReference).orElseThrow().getId();
        List<Map<String, Object>> claimants = jdbcTemplate.queryForList(
            "SELECT p.first_name, p.org_name, p.organisation_id, s.address_line1 AS service,"
                + " r.address_line1 AS registered FROM claim_party cp"
                + " JOIN claim c ON c.id = cp.claim_id JOIN party p ON p.id = cp.party_id"
                + " JOIN address s ON s.id = p.address_id JOIN address r ON r.id = p.registered_address_id"
                + " WHERE c.case_id = ? AND cp.role = 'CLAIMANT' ORDER BY cp.rank", caseId);
        assertThat(claimants).extracting(row -> row.get("first_name"), row -> row.get("org_name"),
                                         row -> row.get("organisation_id"), row -> row.get("service"),
                                         row -> row.get("registered"))
            .containsExactly(
                tuple("Jo", null, "ORG1", "1 Firm Street", "2 Client Street"),
                tuple("Pat", null, "ORG1", "1 Firm Street", "3 Co-owner Road"),
                tuple(null, "Acme Lettings Ltd", "ORG1", "1 Firm Street", "4 Company Road"));
    }

    private static AddressUK addressUk(String line1, String postcode) {
        return AddressUK.builder().addressLine1(line1).postTown("London").postCode(postcode).build();
    }

    private static AddressEntity address(String line1, String postcode) {
        AddressEntity address = new AddressEntity();
        address.setAddressLine1(line1);
        address.setPostTown("London");
        address.setPostcode(postcode);
        return address;
    }
}

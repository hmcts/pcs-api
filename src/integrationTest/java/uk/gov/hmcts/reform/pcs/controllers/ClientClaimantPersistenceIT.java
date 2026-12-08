package uk.gov.hmcts.reform.pcs.controllers;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimMadeFor;
import uk.gov.hmcts.reform.pcs.ccd.entity.AddressEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@PcsCcdEventTest
@DisplayName("A client claimant keeps its registered address apart from the address for service")
class ClientClaimantPersistenceIT extends AbstractPostgresContainerIT {

    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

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

    private static AddressEntity address(String line1, String postcode) {
        AddressEntity address = new AddressEntity();
        address.setAddressLine1(line1);
        address.setPostTown("London");
        address.setPostcode(postcode);
        return address;
    }
}

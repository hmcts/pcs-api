package uk.gov.hmcts.reform.pcs.ccd.view;

import com.launchdarkly.sdk.server.integrations.TestData;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.time.LocalDateTime;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Data-store reads every case through the persistence endpoint. With a pool of one connection a read that
 * borrows a second connection, as it does when the case view runs outside a transaction, cannot complete.
 */
@PcsCcdEventTest
@TestPropertySource(properties = {
    "spring.datasource.hikari.maximum-pool-size=1",
    "spring.datasource.hikari.minimum-idle=1",
    "spring.datasource.hikari.connection-timeout=2000"
})
class CaseReadConnectionIT extends AbstractPostgresContainerIT {

    @Autowired
    private IssuedCases cases;
    @Autowired
    private TestData flags;
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;

    private CcdEventTestSupport.Actor dataStore;
    private long reference;

    @BeforeEach
    void caseWithAHearingAndTheHearingTab() {
        dataStore = events.registerActor("Data", "Store", "caseworker-pcs", "hearing-centre-admin");
        reference = cases.issue();
        cases.hearing(reference, LocalDateTime.of(2030, 1, 2, 10, 0), false);
        flags.update(flags.flag(FeatureFlag.HEARING_AND_NOTIFICATION_TABS.key()).variationForAll(true));
    }

    @AfterEach
    void restoreFlags() {
        flags.update(flags.flag(FeatureFlag.HEARING_AND_NOTIFICATION_TABS.key()).variationForAll(false));
    }

    @Test
    void readingACaseThroughThePersistenceEndpointUsesOneConnection() throws Exception {
        mockMvc.perform(get("/ccd-persistence/cases")
            .header("Authorization", dataStore.authorisation())
            .header("ServiceAuthorization", "Bearer service-token")
            .param("case-refs", String.valueOf(reference)))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$[0].case_details.id").value(reference))
            .andExpect(jsonPath("$[0].case_details.case_data.hearingListMarkdown").value(containsString("Scheduled")));
    }
}

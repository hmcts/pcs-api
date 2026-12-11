package uk.gov.hmcts.reform.pcs;

import static uk.gov.hmcts.reform.pcs.ccd.accesscontrol.GroupAccessType.SOLICITOR_ORG_CLAIMANT_ACCESS;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import uk.gov.hmcts.reform.pcs.reference.dto.OrganisationDetailsResponse;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;

import java.util.List;

/**
 * Stubs organisation lookups for local and CFTLib test runs. With AAT auth (the preview pod) the real rd-professional
 * in AAT answers instead, and the pod's role assignments are seeded from its organisations.
 *
 * <p>PRD (rd-professional) is not bundled in CFTLib, so any call through
 * {@link OrganisationService} would fail with a connection error. This {@code @Primary}
 * override returns a fixed test organisation, bypassing PRD entirely, so that case creation
 * (which requires an org ID for group-access derivation) succeeds. The org ID must match
 * the {@code caseAccessGroupId} configured in {@code cftlib-am-role-assignments.json}.</p>
 */
@Configuration
@ConditionalOnExpression("'${RSE_LIB_AUTH_MODE:local}'.toLowerCase() != 'aat'")
public class CftlibOrganisationConfig {

    /**
     * Must match the {@code caseAccessGroupId} suffix in cftlib-am-role-assignments.json.
     */
    static final String TEST_ORG_ID = "TEST-123";

    @Bean("cftlibOrganisationService")
    @Primary
    public OrganisationService organisationService() {
        return new OrganisationService(null, null, null) {
            @Override
            public OrganisationDetailsResponse getOrganisationDetailsForCurrentUser() {
                OrganisationDetailsResponse response = new OrganisationDetailsResponse();
                response.setOrganisationIdentifier(TEST_ORG_ID);
                response.setOrganisationProfileIds(List.of(SOLICITOR_ORG_CLAIMANT_ACCESS.getOrganisationProfileId()));
                response.setName("Test Organisation");
                response.setContactInformation(List.of(
                    OrganisationDetailsResponse.ContactInformation.builder()
                                                           .addressLine1("10 Org Street")
                                                           .townCity("Cardiff")
                                                           .postCode("CF24 5JT")
                                                           .build())
                );
                return response;
            }

            @Override
            public OrganisationDetailsResponse getOrganisationDetails(String userId) {
                return getOrganisationDetailsForCurrentUser();
            }

            @Override
            public String getOrganisationIdForCurrentUser() {
                return TEST_ORG_ID;
            }

            @Override
            public String getOrganisationIdentifier(String userId) {
                return TEST_ORG_ID;
            }

            @Override
            public String requireOrganisationIdForCurrentUser() {
                return TEST_ORG_ID;
            }

            @Override
            public String getOrganisationNameForCurrentUser() {
                return "Test Organisation";
            }

            @Override
            public String getOrganisationName(String userId) {
                return getOrganisationNameForCurrentUser();
            }
        };
    }
}

package uk.gov.hmcts.reform.pcs.hearings.service;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RequestBody;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.pcs.hearings.model.CaseDetails;
import uk.gov.hmcts.reform.pcs.hearings.model.DeleteHearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.model.GetHearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.model.HearingResponse;
import uk.gov.hmcts.reform.pcs.hearings.model.UpdateHearingRequest;
import uk.gov.hmcts.reform.pcs.hearings.service.api.HmcHearingApi;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;

@Slf4j
@Service
public class HmcHearingService {

    private final HmcHearingApi hmcHearingApi;
    private final AuthTokenGenerator authTokenGenerator;
    private final IdamTokenProvider systemUpdateUserTokenProvider;
    @Value("${hmc.deployment-id}")
    private String hmctsDeploymentId;

    public HmcHearingService(
        HmcHearingApi hmcHearingApi,
        AuthTokenGenerator authTokenGenerator,
        @Qualifier("systemUpdateUserTokenProvider") IdamTokenProvider systemUpdateUserTokenProvider
    ) {
        this.hmcHearingApi = hmcHearingApi;
        this.authTokenGenerator = authTokenGenerator;
        this.systemUpdateUserTokenProvider = systemUpdateUserTokenProvider;
    }

    public HearingResponse createHearing(@RequestBody HearingRequest hearingPayload) {
        return hmcHearingApi.createHearing(systemUpdateUserTokenProvider.getAuthToken(), authTokenGenerator.generate(),
                                           hmctsDeploymentId, hearingPayload);
    }

    public HearingResponse updateHearing(String id, @RequestBody UpdateHearingRequest hearingPayload) {
        return hmcHearingApi.updateHearing(systemUpdateUserTokenProvider.getAuthToken(), authTokenGenerator.generate(),
                                           hmctsDeploymentId, id, hearingPayload);
    }

    public HearingResponse deleteHearing(String id, @RequestBody DeleteHearingRequest hearingDeletePayload) {
        return hmcHearingApi.deleteHearing(systemUpdateUserTokenProvider.getAuthToken(), authTokenGenerator.generate(),
                                           hmctsDeploymentId, id, hearingDeletePayload);
    }

    public GetHearingResponse getHearing(String id) {
        GetHearingResponse response;
        try {
            response = hmcHearingApi.getHearing(systemUpdateUserTokenProvider.getAuthToken(),
                                                authTokenGenerator.generate(), hmctsDeploymentId, id, null);
        } catch (FeignException e) {
            log.error("HMC GET hearing failed: hearing {}, status {}", id, e.status());
            throw e;
        }
        log.info("HMC GET hearing: case {}, hearing {}, status 200", caseReferenceOf(response), id);
        return response;
    }

    private static String caseReferenceOf(GetHearingResponse response) {
        CaseDetails caseDetails = response == null ? null : response.getCaseDetails();
        return caseDetails == null ? null : caseDetails.getCaseRef();
    }
}

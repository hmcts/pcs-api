package uk.gov.hmcts.reform.pcs.hearings.service;

import feign.FeignException;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.bind.annotation.RequestBody;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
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
    // Preview only: HMC reads the case from this CCD data store instead of its own. Null (header
    // omitted) when not configured.
    private String dataStoreUrl;

    public HmcHearingService(
        HmcHearingApi hmcHearingApi,
        AuthTokenGenerator authTokenGenerator,
        @Qualifier("systemUpdateUserTokenProvider") IdamTokenProvider systemUpdateUserTokenProvider
    ) {
        this.hmcHearingApi = hmcHearingApi;
        this.authTokenGenerator = authTokenGenerator;
        this.systemUpdateUserTokenProvider = systemUpdateUserTokenProvider;
    }

    @Value("${hmc.data-store-url:}")
    void setDataStoreUrl(String dataStoreUrl) {
        this.dataStoreUrl = StringUtils.trimToNull(dataStoreUrl);
    }

    public HearingResponse createHearing(@RequestBody HearingRequest hearingPayload) {
        return hmcHearingApi.createHearing(systemUpdateUserTokenProvider.getAuthToken(), authTokenGenerator.generate(),
                                           hmctsDeploymentId, dataStoreUrl, hearingPayload);
    }

    public HearingResponse updateHearing(String id, @RequestBody UpdateHearingRequest hearingPayload) {
        return hmcHearingApi.updateHearing(systemUpdateUserTokenProvider.getAuthToken(), authTokenGenerator.generate(),
                                           hmctsDeploymentId, dataStoreUrl, id, hearingPayload);
    }

    public HearingResponse deleteHearing(String id, @RequestBody DeleteHearingRequest hearingDeletePayload) {
        return hmcHearingApi.deleteHearing(systemUpdateUserTokenProvider.getAuthToken(), authTokenGenerator.generate(),
                                           hmctsDeploymentId, dataStoreUrl, id, hearingDeletePayload);
    }

    public GetHearingResponse getHearing(String caseReference, String hearingId) {
        GetHearingResponse response;
        try {
            response = hmcHearingApi.getHearing(systemUpdateUserTokenProvider.getAuthToken(),
                                                authTokenGenerator.generate(), hmctsDeploymentId, dataStoreUrl,
                                                hearingId, null);
        } catch (FeignException e) {
            log.error("HMC GET hearing failed: case {}, hearing {}, status {}", caseReference, hearingId, e.status());
            throw e;
        }
        log.info("HMC GET hearing: case {}, hearing {}, status {}", caseReference, hearingId, HttpStatus.OK.value());
        return response;
    }
}

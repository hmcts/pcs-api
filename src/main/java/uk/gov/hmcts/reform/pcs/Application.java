package uk.gov.hmcts.reform.pcs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;
import uk.gov.hmcts.reform.ccd.client.CaseAssignmentApi;
import uk.gov.hmcts.reform.ccd.client.CoreCaseDataApi;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
import uk.gov.hmcts.reform.docassembly.DocAssemblyApi;
import uk.gov.hmcts.reform.fees.client.FeesApi;
import uk.gov.hmcts.reform.idam.client.IdamApi;
import uk.gov.hmcts.reform.pcs.am.RoleAssignmentApi;
import uk.gov.hmcts.reform.pcs.camunda.TaskManagementApi;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.SendLetterStatusApi;
import uk.gov.hmcts.reform.pcs.camunda.WorkAllocationWorkflowApi;
import uk.gov.hmcts.reform.pcs.hearings.service.api.HmcHearingApi;
import uk.gov.hmcts.reform.pcs.idam.IdamUserInfoApi;
import uk.gov.hmcts.reform.pcs.location.service.api.LocationReferenceApi;
import uk.gov.hmcts.reform.pcs.reference.api.CommonDataApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdCaseworkerApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdProfessionalApi;
import uk.gov.hmcts.reform.payments.client.PaymentsApi;
import uk.gov.hmcts.reform.sendletter.api.proxy.SendLetterApiProxy;

@SpringBootApplication(
    scanBasePackages = {
        "uk.gov.hmcts.reform.pcs",
        "uk.gov.hmcts.ccd.sdk"
    },
    excludeName = {
        "uk.gov.hmcts.reform.ccd.client.CoreCaseDataClientAutoConfiguration",
        "uk.gov.hmcts.reform.sendletter.SendLetterAutoConfiguration",
        "cft.rpe.legacy.s2s.support.config.RpeS2SAutoConfiguration",
        "cft.idam.legacy.auth.support.config.DefaultPasswordGrantAutoConfiguration"
    }
)
@SuppressWarnings("HideUtilityClassConstructor") // Spring needs a constructor, it's not a utility class
@EnableFeignClients(
    clients = {
        HmcHearingApi.class,
        LocationReferenceApi.class,
        IdamUserInfoApi.class,
        IdamApi.class, // not used by pcs-api code; required so ccd-sdk's IdamClient can wire.
        RdCaseworkerApi.class,
        RdJudicialApi.class,
        RdProfessionalApi.class,
        CommonDataApi.class,
        FeesApi.class,
        CoreCaseDataApi.class,
        CaseAssignmentApi.class,
        PaymentsApi.class,
        SendLetterApiProxy.class,
        CaseDocumentClientApi.class,
        DocAssemblyApi.class,
        WorkAllocationWorkflowApi.class,
        TaskManagementApi.class,
        RoleAssignmentApi.class,
        SendLetterStatusApi.class
    }
)

@EnableScheduling
public class Application {

    public static void main(final String[] args) {
        SpringApplication.run(Application.class, args);
    }
}

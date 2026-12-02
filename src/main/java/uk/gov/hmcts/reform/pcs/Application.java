package uk.gov.hmcts.reform.pcs;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;
import uk.gov.hmcts.reform.ccd.document.am.feign.CaseDocumentClientApi;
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
import uk.gov.hmcts.reform.pcs.reference.api.RdJudicialApi;
import uk.gov.hmcts.reform.pcs.reference.api.RdProfessionalApi;

@SpringBootApplication(
    scanBasePackages = {
        "uk.gov.hmcts.reform.docassembly",
        "uk.gov.hmcts.reform.pcs",
        "uk.gov.hmcts.ccd.sdk",
        "uk.gov.hmcts.reform.payments.client",
        "uk.gov.hmcts.reform.ccd.client",
        "uk.gov.hmcts.reform.sendletter"
    })
@SuppressWarnings("HideUtilityClassConstructor") // Spring needs a constructor, it's not a utility class
@EnableFeignClients(
    clients = {
        HmcHearingApi.class,
        LocationReferenceApi.class,
        IdamUserInfoApi.class,
        IdamApi.class, // not used by pcs-api code; required so ccd-sdk's IdamClient can wire.
        RdJudicialApi.class,
        RdProfessionalApi.class,
        CommonDataApi.class,
        FeesApi.class,
        CaseDocumentClientApi.class,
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

package uk.gov.hmcts.reform.pcs.config;

import com.github.kagkarlsson.scheduler.Scheduler;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import uk.gov.hmcts.ccd.sdk.testing.EnableCcdEventTesting;
import uk.gov.hmcts.reform.authorisation.generators.AuthTokenGenerator;
import uk.gov.hmcts.reform.ccd.client.CaseAssignmentApi;
import uk.gov.hmcts.reform.idam.client.IdamClient;
import uk.gov.hmcts.reform.pcs.camunda.CamundaService;
import uk.gov.hmcts.reform.pcs.camunda.TaskManagementApi;
import uk.gov.hmcts.reform.pcs.ccd.event.genapp.GenAppWaTaskService;
import uk.gov.hmcts.reform.pcs.ccd.repository.DefendantResponseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeFormDocumentGenerator;
import uk.gov.hmcts.reform.pcs.ccd.service.claimform.ClaimActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.service.genapp.GenAppDocumentGenerator;
import uk.gov.hmcts.reform.pcs.document.service.DocAssemblyService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.FeeService;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentCallbackStrategyFactory;
import uk.gov.hmcts.reform.pcs.feesandpay.service.PaymentService;
import uk.gov.hmcts.reform.pcs.hearings.service.ServiceHearingValuesMapper;
import uk.gov.hmcts.reform.pcs.hearings.service.api.HmcHearingApi;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;
import uk.gov.hmcts.reform.pcs.idam.IdamAuthenticator;
import uk.gov.hmcts.reform.pcs.idam.IdamUserInfoApi;
import uk.gov.hmcts.reform.pcs.notify.service.NotificationService;
import uk.gov.hmcts.reform.pcs.reference.service.OrganisationService;
import uk.gov.hmcts.reform.pcs.security.IdamTokenProvider;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * The application context the integration tests share. Put it on a test that extends
 * {@link AbstractPostgresContainerIT}, for the database. The SDK test support answers IDAM, S2S and
 * role assignment, so a test registers actors rather than stubbing clients.
 *
 * <p>Every test sees the same mocks and spies, so a test that needs different ones would get a context
 * of its own. Services outside pcs-api are mocks. pcs-api's own services, and the clients the SDK test
 * support answers, are spies: they run for real until a test stubs them with {@code doReturn}.
 *
 * <p>No scheduler runs the jobs an event schedules; a test runs them itself, so it knows when they ran.
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@SpringBootTest(properties = {
    "launchdarkly.offline-mode=true",
    "db-scheduler.executor-enabled=false",
    "ccd.doc-toolkit.jobs.enabled=true",
    "ccd.doc-toolkit.jobs.worker.enabled=true",
    "ccd.doc-toolkit.jobs.worker.poll-delay=1h"
})
@ActiveProfiles("integration")
@AutoConfigureMockMvc
@EnableCcdEventTesting
@Import({IssuedCases.class, TestFeatureFlags.class})
@MockitoBean(types = {
    CamundaService.class,
    DocAssemblyService.class,
    HmcHearingApi.class,
    Scheduler.class,
    TaskManagementApi.class
})
@MockitoSpyBean(types = {
    AccessCodeFormDocumentGenerator.class,
    AuthTokenGenerator.class,
    CaseAssignmentApi.class,
    ClaimActivityLogService.class,
    DefendantResponseRepository.class,
    DocumentImportService.class,
    FeatureToggleService.class,
    FeeService.class,
    GenAppDocumentGenerator.class,
    GenAppWaTaskService.class,
    IdamAuthenticator.class,
    IdamClient.class,
    IdamUserInfoApi.class,
    LocationReferenceService.class,
    NotificationService.class,
    OrganisationService.class,
    PaymentCallbackStrategyFactory.class,
    PaymentService.class,
    SecurityContextService.class,
    ServiceHearingValuesMapper.class
})
@MockitoSpyBean(name = "systemUpdateUserTokenProvider", types = IdamTokenProvider.class)
public @interface PcsCcdEventTest {
}

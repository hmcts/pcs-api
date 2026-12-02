package uk.gov.hmcts.reform.pcs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Loads the Work Allocation definitions into the Camunda that runs beside cftlib in the preview pod, and keeps the
 * task-monitor TERMINATION job running, which nothing else triggers outside the cron-driven environments.
 *
 * <p>Only active when CFTLIB_WA_BOOTSTRAP is "true", which only the preview pod's Helm template sets.</p>
 */
@Component
class CftlibWorkAllocationBootstrap {

    private static final Logger LOG = LoggerFactory.getLogger(CftlibWorkAllocationBootstrap.class);

    private static final String PCS_TENANT = "pcs";
    private static final long WAIT_LOG_INTERVAL_MILLIS = 60_000;
    private static final long RETRY_DELAY_MILLIS = 5_000;
    // Camunda answers an unparseable DMN or BPMN with a 500, so error responses are retried only briefly.
    private static final int MAX_ERROR_RESPONSES = 6;

    private final RestClient restClient = RestClient.create();
    private final String camundaUrl = env("CAMUNDA_URL", "http://localhost:8999/engine-rest");
    private final String s2sUrl = env("CFTLIB_S2S_URL", "http://localhost:8489");
    private final String taskMonitorUrl = env("TASK_MONITOR_URL", "http://localhost:8077");
    private final Path bpmnDirectory = Path.of(env("WA_BPMN_DIR", "/opt/wa-bpmn/resources"));
    private final long terminationIntervalSeconds = Long.parseLong(env("WA_TERMINATION_INTERVAL_SECONDS", "60"));

    boolean isEnabled() {
        return "true".equals(System.getenv("CFTLIB_WA_BOOTSTRAP"));
    }

    /**
     * Blocks until Camunda is reachable and every DMN and BPMN is deployed, retrying without limit, then starts the
     * periodic TERMINATION job.
     */
    void deployAndSchedule() throws IOException {
        awaitCamunda();
        deployUntilSuccessful();
        scheduleTerminationJob();
    }

    private void awaitCamunda() {
        long lastLogged = System.currentTimeMillis();
        while (!camundaIsUp()) {
            if (System.currentTimeMillis() - lastLogged >= WAIT_LOG_INTERVAL_MILLIS) {
                LOG.info("Still waiting for Camunda at {}", camundaUrl);
                lastLogged = System.currentTimeMillis();
            }
            sleep(RETRY_DELAY_MILLIS);
        }
        LOG.info("Camunda is up at {}", camundaUrl);
    }

    private boolean camundaIsUp() {
        try {
            restClient.get().uri(camundaUrl + "/version").retrieve().toBodilessEntity();
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    private void deployUntilSuccessful() throws IOException {
        var dmns = new PathMatchingResourcePatternResolver().getResources("classpath:dmn/*.dmn");
        var bpmns = listBpmns();
        var currentFile = "";
        var errorResponses = 0;
        var lastFailedFile = "";
        while (true) {
            try {
                for (Resource dmn : dmns) {
                    currentFile = dmn.getFilename();
                    deploy(dmn, dmn.getFilename(), PCS_TENANT);
                }
                for (Path bpmn : bpmns) {
                    currentFile = bpmn.getFileName().toString();
                    deploy(new FileSystemResource(bpmn), bpmn.getFileName().toString(), null);
                }
                LOG.info("Deployed {} DMNs and {} BPMNs to Camunda", dmns.length, bpmns.size());
                return;
            } catch (HttpClientErrorException e) {
                throw rejected(currentFile, e);
            } catch (HttpServerErrorException e) {
                errorResponses = currentFile.equals(lastFailedFile) ? errorResponses + 1 : 1;
                lastFailedFile = currentFile;
                if (errorResponses >= MAX_ERROR_RESPONSES) {
                    throw rejected(currentFile, e);
                }
                LOG.warn("Camunda failed to deploy {}, retrying: {}", currentFile, e.getMessage());
                sleep(RETRY_DELAY_MILLIS);
            } catch (RuntimeException e) {
                LOG.warn("Camunda deployment failed on {}, retrying: {}", currentFile, e.getMessage());
                sleep(RETRY_DELAY_MILLIS);
            }
        }
    }

    // The same request keeps being refused, so retrying only hides it until the startup probe gives up.
    private IllegalStateException rejected(String file, HttpStatusCodeException e) {
        LOG.error("Camunda rejected {} with {}: {}", file, e.getStatusCode(), e.getResponseBodyAsString());
        return new IllegalStateException("Camunda rejected " + file, e);
    }

    private List<Path> listBpmns() throws IOException {
        var bpmns = new ArrayList<Path>();
        if (Files.isDirectory(bpmnDirectory)) {
            try (Stream<Path> files = Files.list(bpmnDirectory)) {
                files.filter(file -> file.toString().endsWith(".bpmn")).sorted().forEach(bpmns::add);
            }
        }
        return bpmns;
    }

    private void deploy(Resource file, String name, String tenantId) {
        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("deployment-name", name);
        body.add("deploy-changed-only", "true");
        body.add("deployment-source", "pcs");
        if (tenantId != null) {
            body.add("tenant-id", tenantId);
        }
        body.add("file", file);

        restClient.post()
            .uri(camundaUrl + "/deployment/create")
            .contentType(MediaType.MULTIPART_FORM_DATA)
            .body(body)
            .retrieve()
            .toBodilessEntity();
    }

    private void scheduleTerminationJob() {
        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            var thread = new Thread(runnable, "cftlib-wa-termination");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(this::triggerTerminationJob, 0, terminationIntervalSeconds, TimeUnit.SECONDS);
    }

    private void triggerTerminationJob() {
        try {
            var serviceToken = restClient.post()
                .uri(s2sUrl + "/testing-support/lease")
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"microservice\":\"wa_task_management_api\"}")
                .retrieve()
                .body(String.class);

            restClient.post()
                .uri(taskMonitorUrl + "/monitor/tasks/jobs")
                .header("ServiceAuthorization", "Bearer " + serviceToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"job_details\":{\"name\":\"TERMINATION\"}}")
                .retrieve()
                .toBodilessEntity();
        } catch (RuntimeException e) {
            LOG.warn("Could not trigger the TERMINATION job: {}", e.getMessage());
        }
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("Interrupted while waiting for Work Allocation", e);
        }
    }

    private static String env(String name, String defaultValue) {
        var value = System.getenv(name);
        return value == null || value.isBlank() ? defaultValue : value;
    }
}

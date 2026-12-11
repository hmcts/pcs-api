package uk.gov.hmcts.reform.pcs;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.rse.ccd.lib.api.CFTLib;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * The parts of Work Allocation that cftlib's {@code wa} feature leaves to the service: PCS's own DMNs, which carry
 * the PCS tenant, and the task-monitor TERMINATION job, which cftlib only runs when asked. Cftlib itself deploys WA's
 * task process and runs the WA services.
 */
@Component
class CftlibWorkAllocation {

    private static final Logger LOG = LoggerFactory.getLogger(CftlibWorkAllocation.class);

    private static final String PCS_TENANT = "pcs";
    private static final String TERMINATION_JOB = "TERMINATION";
    private static final long TERMINATION_INTERVAL_SECONDS = 60;

    boolean isEnabled() {
        return CftlibFeatures.enabled("wa");
    }

    void deployDmnsAndScheduleTermination(CFTLib lib) throws IOException {
        var dmns = copyDmnsToDisk();
        lib.importCamundaDefinitions(PCS_TENANT, dmns);
        LOG.info("Deployed {} PCS DMNs to Camunda", dmns.length);

        var scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
            var thread = new Thread(runnable, "cftlib-wa-termination");
            thread.setDaemon(true);
            return thread;
        });
        scheduler.scheduleWithFixedDelay(() -> runTermination(lib), 0, TERMINATION_INTERVAL_SECONDS, TimeUnit.SECONDS);
    }

    private void runTermination(CFTLib lib) {
        try {
            lib.runWaTaskMonitorJob(TERMINATION_JOB);
        } catch (RuntimeException e) {
            LOG.warn("Could not run the {} job: {}", TERMINATION_JOB, e.getMessage());
        }
    }

    // The deployment is made from files, and the DMNs are classpath resources, which a jar does not expose as files.
    private File[] copyDmnsToDisk() throws IOException {
        var directory = Files.createTempDirectory("pcs-dmn");
        directory.toFile().deleteOnExit();
        return Arrays.stream(dmnResources())
            .map(dmn -> copy(dmn, directory))
            .toArray(File[]::new);
    }

    private static Resource[] dmnResources() {
        try {
            return new PathMatchingResourcePatternResolver().getResources("classpath:dmn/*.dmn");
        } catch (IOException e) {
            throw new IllegalStateException("Could not list the DMNs", e);
        }
    }

    private static File copy(Resource dmn, Path directory) {
        var target = directory.resolve(dmn.getFilename());
        try (InputStream in = dmn.getInputStream()) {
            Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            throw new IllegalStateException("Could not read " + dmn.getFilename(), e);
        }
        target.toFile().deleteOnExit();
        return target.toFile();
    }
}

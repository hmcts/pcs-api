package uk.gov.hmcts.reform.pcs;

import io.micrometer.core.instrument.util.IOUtils;
import org.springframework.context.annotation.Lazy;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.core.io.ResourceLoader;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.CCDDefinitionGenerator;
import uk.gov.hmcts.reform.pcs.ccd.CaseType;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.rse.ccd.lib.api.CFTLib;
import uk.gov.hmcts.rse.ccd.lib.api.CFTLibConfigurer;

import java.io.File;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;

import static java.util.stream.Collectors.toCollection;

/**
 * Configures the CFTLib with the required users, roles and CCD definitions.
 * The Cftlib will find and execute this configuration class once all services are ready.
 */
@Component
public class CftlibConfig implements CFTLibConfigurer {

    private final CCDDefinitionGenerator configWriter;
    private final CftlibWorkAllocation workAllocation;
    private final CftlibAatUsers aatUsers;

    public CftlibConfig(@Lazy CCDDefinitionGenerator configWriter,
                        CftlibWorkAllocation workAllocation,
                        CftlibAatUsers aatUsers) {
        this.configWriter = configWriter;
        this.workAllocation = workAllocation;
        this.aatUsers = aatUsers;
    }

    @Override
    public void configure(CFTLib lib) throws Exception {
        if (CftlibFeatures.aatAuth()) {
            aatUsers.seed(lib);
        } else {
            createSimulatorUsers(lib);
        }

        createAccessProfiles(lib);
        if (!CftlibFeatures.aatAuth()) {
            createRoleAssignments(lib);
        }

        // Generate CCD definitions
        configWriter.generateAllCaseTypesToJSON(new File("build/definitions"));

        // Import CCD definitions
        lib.importJsonDefinition(new File("build/definitions/" + CaseType.getCaseType()));

        if (workAllocation.isEnabled()) {
            workAllocation.deployDmnsAndScheduleTermination(lib);
        }

        signalConfigured();
    }

    private void createSimulatorUsers(CFTLib lib) {
        createStandardUsers(lib);
        createQuickLoginUsers(lib);
    }

    private void createStandardUsers(CFTLib lib) {
        var users = new HashMap<String, List<String>>();
        users.put("caseworker@pcs.com", List.of("caseworker", "caseworker-pcs"));
        users.put("data.store.idam.system.user@gmail.com", List.of());
        users.put("ccd.import@pcs.com", List.of("ccd-import"));
        users.put("pcs-system-user@localhost",
                  List.of("caseworker", "caseworker-pcs", "ccd-import", "pcs-system-update"));
        users.put("pcs-superuser@localhost", List.of("caseworker", "caseworker-pcs", "caseworker-pcs-superuser"));
        users.put("wa-system-user@localhost",
                  List.of("caseworker", "caseworker-civil", "caseworker-wa-task-configuration"));
        users.put("exui-system-user@localhost", List.of("caseworker", "caseworker-pcs", "ccd-import"));
        users.put("prd-admin-user@localhost", List.of());
        users.put("master.caa@gmail.com", List.of("caseworker-caa"));

        for (var entry : users.entrySet()) {
            lib.createIdamUser(entry.getKey(), entry.getValue().toArray(new String[0]));
        }
    }

    /**
     * Creates the file named by CFTLIB_READY_FILE, if set, so the preview pod's probes can tell that configuration has
     * finished, including the Work Allocation deployment where it applies, and not merely that the port is open.
     */
    private void signalConfigured() throws IOException {
        var readyFile = System.getenv("CFTLIB_READY_FILE");
        if (readyFile != null && !readyFile.isBlank()) {
            Files.writeString(Path.of(readyFile), "configured\n");
        }
    }

    /**
     * Quick Login provides a button on the IDAM Simulator login screen for the user
     * to save having to enter the username.
     * @param lib The CFTLib instance
     */
    public void createQuickLoginUsers(CFTLib lib) {

        lib.createIdamUser(UserBuilder.idamUserBuilder()
                               .quickLoginLabel("Internal")
                               .surname("Hearing Centre TL")
                               .email("pcs-hearing-centre-team-leader-01@localhost")
                               .roles(List.of("caseworker", "caseworker-pcs", "hearing-manager", "hearing-viewer"))
                               .build());

        lib.createIdamUser(UserBuilder.idamUserBuilder()
                               .quickLoginLabel("Internal")
                               .surname("Judge")
                               .email("judge@pcs.com")
                               .roles(List.of("caseworker", "caseworker-pcs"))
                               .build());

        lib.createIdamUser(UserBuilder.idamUserBuilder()
                               .quickLoginLabel("Legal Reps")
                               .surname("PCS Solicitor")
                               .email("pcs-solicitor1@test.com")
                               .roles(List.of("caseworker", "caseworker-pcs-solicitor"))
                               .build());

        lib.createIdamUser(UserBuilder.idamUserBuilder()
                               .quickLoginLabel("Legal Reps")
                               .surname("Defendant Solicitor")
                               .email("pcs-defendant-solicitor@test.com")
                               .roles(List.of("pui-case-manager", "caseworker",
                                              "caseworker-pcs-solicitor",  "caseworker-pcs"))
                               .build());

        lib.createIdamUser(UserBuilder.idamUserBuilder()
                               .quickLoginLabel("Citizens")
                               .surname("Citizen")
                               .email("citizen@pcs.com")
                               .roles(List.of("citizen"))
                               .build());

        lib.createIdamUser(UserBuilder.idamUserBuilder()
                               .quickLoginLabel("Citizens")
                               .surname("Defendant 1")
                               .email("defendant1@localhost")
                               .roles(List.of("citizen"))
                               .build());

        lib.createIdamUser(UserBuilder.idamUserBuilder()
                               .quickLoginLabel("Citizens")
                               .surname("Defendant 2")
                               .email("defendant2@localhost")
                               .roles(List.of("citizen"))
                               .build());

    }

    private void createAccessProfiles(CFTLib lib) {
        List<String> roleNames = Arrays.stream(UserRole.values())
            .map(UserRole::getRole)
            .collect(toCollection(ArrayList::new));

        roleNames.add("caseworker");
        roleNames.add("caseworker-ras-validation");
        roleNames.add("GS_profile");
        roleNames.add("caseworker-wa-task-configuration");
        roleNames.add("pui-case-manager");
        roleNames.add("caseworker-caa");
        roleNames.add("caseworker-pcs-superuser");

        lib.createRoles(roleNames.toArray(new String[0]));
    }

    private void createRoleAssignments(CFTLib lib) throws IOException {
        ResourceLoader resourceLoader = new DefaultResourceLoader();
        var json = IOUtils.toString(resourceLoader.getResource("classpath:cftlib-am-role-assignments.json")
                                        .getInputStream(), Charset.defaultCharset());
        lib.configureRoleAssignments(json);
    }

}

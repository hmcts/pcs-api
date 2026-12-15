package uk.gov.hmcts.reform.pcs.ccd.config;

import lombok.SneakyThrows;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.generator.ConfigGenerator;
import uk.gov.hmcts.ccd.sdk.generator.JsonUtils;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Supplies the complex-member display parameter, which the SDK's CCD annotation cannot express. */
@Component
public class BailiffDetailsDefinition implements ConfigGenerator<PCSCase, State, UserRole> {

    public static final String SEARCH_FILTER = "#ARGUMENT(CATEGORY-ADMIN)";

    @Override
    @SneakyThrows
    public void write(File outputFolder, ResolvedCCDConfig<PCSCase, State, UserRole> config) {
        if (config.getCaseClass() != PCSCase.class) {
            return;
        }
        List<Map<String, Object>> fields = List.of(
            Map.of("LiveFrom", JsonUtils.DEFAULT_LIVE_FROM, "ID", "BailiffDetails", "ListElementCode", "name",
                "ElementLabel", "Name", "FieldType", "StaffUser", "DisplayOrder", 1,
                "DisplayContextParameter", SEARCH_FILTER, "SecurityClassification", "Public"),
            // Text keeps the business-approved fallback as plain text, without a mailto:Not provided link.
            Map.of("LiveFrom", JsonUtils.DEFAULT_LIVE_FROM, "ID", "BailiffDetails", "ListElementCode", "email",
                "ElementLabel", "Email", "FieldType", "Text", "DisplayOrder", 2,
                "SecurityClassification", "Public")
        );
        Path path = outputFolder.toPath().resolve("ComplexTypes/BailiffDetails.json");
        Files.createDirectories(path.getParent());
        JsonUtils.mergeInto(path, fields, new JsonUtils.AddMissing(), false, "ListElementCode");
    }
}

package uk.gov.hmcts.reform.pcs.data.migration;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;

class FlywayMigrationVersionTest {

    private static final Path MIGRATION_DIRECTORY = Path.of("src/main/resources/db/migration");
    private static final Pattern MIGRATION_FILE_PATTERN = Pattern.compile("^V(\\d+)__.+\\.sql$");
    private static final Pattern LEGACY_VERSION = Pattern.compile("^\\d{3}$");
    // The last sequentially numbered migration; every later migration uses a UTC timestamp version.
    private static final int LAST_LEGACY_VERSION = 82;
    private static final DateTimeFormatter TIMESTAMP_VERSION = DateTimeFormatter.ofPattern("uuuuMMddHHmmss")
        .withResolverStyle(ResolverStyle.STRICT);

    @Test
    void shouldEarlyCatchDuplicateMigrationVersions() throws IOException {
        Map<BigInteger, List<String>> duplicateVersions = migrationFiles().stream()
            .collect(Collectors.groupingBy(
                matcher -> new BigInteger(matcher.group(1)),
                TreeMap::new,
                Collectors.mapping(Matcher::group, Collectors.toList())
            ))
            .entrySet().stream()
            .filter(entry -> entry.getValue().size() > 1)
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue,
                                      (first, second) -> first, TreeMap::new
            ));
        assertThat(duplicateVersions).as("Flyway migration versions must be unique").isEmpty();
    }

    @Test
    void shouldVersionNewMigrationsWithUtcTimestamp() throws IOException {
        List<String> badlyVersioned = migrationFiles().stream()
            .filter(matcher -> !isLegacyVersion(matcher.group(1)) && !isTimestampVersion(matcher.group(1)))
            .map(Matcher::group)
            .toList();
        assertThat(badlyVersioned)
            .as("New migrations must be named VyyyyMMddHHmmss__description.sql using the current UTC time")
            .isEmpty();
    }

    private static boolean isLegacyVersion(String version) {
        return LEGACY_VERSION.matcher(version).matches() && Integer.parseInt(version) <= LAST_LEGACY_VERSION;
    }

    private static boolean isTimestampVersion(String version) {
        try {
            LocalDateTime.parse(version, TIMESTAMP_VERSION);
            return true;
        } catch (DateTimeParseException e) {
            return false;
        }
    }

    private static List<Matcher> migrationFiles() throws IOException {
        try (Stream<Path> files = Files.list(MIGRATION_DIRECTORY)) {
            return files.map(Path::getFileName)
                .map(Path::toString)
                .map(MIGRATION_FILE_PATTERN::matcher)
                .filter(Matcher::matches)
                .toList();
        }
    }
}

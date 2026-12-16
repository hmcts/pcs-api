package uk.gov.hmcts.reform.pcs.ccd.service.bundling;

import com.launchdarkly.sdk.server.integrations.TestData;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.SystemEventExecutor;
import uk.gov.hmcts.ccd.sdk.SystemEventResult;
import uk.gov.hmcts.ccd.sdk.doctoolkit.spring.DocJobsAutoConfiguration;
import uk.gov.hmcts.ccd.sdk.jobs.CaseJobOutcome;
import uk.gov.hmcts.ccd.sdk.jobs.CaseMetadata;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.reform.pcs.ccd.domain.CaseFileCategory;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.domain.respondpossessionclaim.CounterClaimState;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.bundle.CaseBundleEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.respondpossessionclaim.CounterClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.event.order.MakeOrder;
import uk.gov.hmcts.reform.pcs.ccd.repository.CaseBundleRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.DocumentRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.document.DocumentImportService;
import uk.gov.hmcts.reform.pcs.ccd.task.CaseBundleCleanupScheduledTask;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.mockito.Mockito.doThrow;

/**
 * Real PCS events, persistence and projection, the SDK's doc toolkit rendering for real, and the SDK's CDAM
 * fixture. Every change to the case goes through an event; the bundle follows.
 */
@PcsCcdEventTest
class CaseBundleIT extends AbstractPostgresContainerIT {
    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private PcsCaseRepository pcsCases;
    @Autowired
    private DocumentRepository documents;
    @Autowired
    private CaseBundleRepository versions;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DocJobsAutoConfiguration.DocJobWorkerLifecycle worker;
    @Autowired
    private SystemEventExecutor systemEvents;
    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private TestData flags;
    @Autowired
    private RedoCaseBundles redo;
    @Autowired
    private CaseBundleCleanupScheduledTask cleanup;
    @Autowired
    private DocumentImportService documentStore;

    /** Other tests' events queue bundle jobs too; the worker would render those first. */
    @BeforeEach
    void dropOtherCasesJobs() {
        jdbc.update("delete from bundling.doc_job");
    }

    @AfterEach
    void restoreFlags() {
        flags.update(flags.flag(FeatureFlag.CASE_BUNDLE_VIEW.key()).clearTargets().variationForAll(false));
    }

    @Test
    void anEventThatLeavesTheBundleAsItIsQueuesNothing() throws Exception {
        long reference = issued();
        render(reference);
        long builtAt = caseRevision(reference);
        assertThat(latest(reference).getCaseRevision()).isEqualTo(builtAt);

        // A change the bundle does not read.
        event(reference, pcsCase -> pcsCase.setPreActionProtocolCompleted(
            !Boolean.TRUE.equals(pcsCase.getPreActionProtocolCompleted())));
        render(reference);

        // The bundle still shows the case as at the revision it was built at, which is still accurate.
        assertThat(caseRevision(reference)).isGreaterThan(builtAt);
        assertThat(versions(reference)).singleElement()
            .satisfies(bundle -> assertThat(bundle.getCaseRevision()).isEqualTo(builtAt));
    }

    @Test
    void projectsTheJudgesBundleWithoutAddingItToTheDocumentTable() throws Exception {
        long reference = issued();
        event(reference, pcsCase -> pcsCase.addDocuments(List.of(
            document("Witness.pdf", CaseFileCategory.EVIDENCE, LocalDate.of(2026, 1, 10)),
            document("Inspection.pdf", CaseFileCategory.EVIDENCE, LocalDate.of(2026, 1, 5)),
            document("Claim.pdf", CaseFileCategory.STATEMENTS_OF_CASE, LocalDate.of(2026, 1, 2)))));
        render(reference);
        CaseBundleEntity first = latest(reference);
        flags.update(flags.flag(FeatureFlag.CASE_BUNDLE_VIEW.key()).variationForAll(true));
        PCSCase judge = view(reference, "judge");
        assertThat(judge.getCaseBundles()).singleElement()
            .satisfies(bundle -> assertThat(bundle.getValue().getDocumentUrl()).isEqualTo(first.getUrl()));
        assertThat(judge.getAllDocuments()).extracting(document -> document.getValue().getUrl())
            .doesNotContain(first.getUrl());
        for (String role : List.of("hearing-centre-admin", "hearing-centre-team-leader")) {
            PCSCase staff = view(reference, role);
            assertThat(staff.getCaseBundles()).singleElement()
                .satisfies(bundle -> assertThat(bundle.getValue().getDocumentUrl()).isEqualTo(first.getUrl()));
            assertThat(staff.getCaseTitleMarkdown()).contains("/documentsv2/" + first.getDocumentId() + "/binary");
        }
        for (String role : List.of("bailiff-admin", "caseworker-pcs-solicitor", "citizen", "ctsc")) {
            PCSCase excluded = view(reference, role);
            assertThat(excluded.getCaseBundles()).as(role).isNull();
            assertThat(excluded.getCaseTitleMarkdown()).as(role).doesNotContain("/documentsv2/");
        }
        // The bundle is available when the judge starts an order.
        assertThat(orderBundle(reference)).isEqualTo(new OrderStart.CaseBundle(
            first.getDocumentId(), first.getFileName(), first.getCreatedAt()));
        transaction.executeWithoutResult(status -> assertThat(pcsCases.findByCaseReference(reference).orElseThrow()
            .getDocuments()).hasSize(3));
    }

    @Test
    void amendmentsAndRemovalUpdateTheBundleAndEarlierVersionsAreKept() throws Exception {
        long reference = issued();
        event(reference, pcsCase -> pcsCase.addDocuments(List.of(
            document("Witness.pdf", CaseFileCategory.EVIDENCE, LocalDate.of(2026, 1, 1)))));
        render(reference);
        UUID sourceId = transaction.execute(status -> pcsCases.findByCaseReference(reference).orElseThrow()
            .getDocuments().iterator().next().getId());

        event(reference, pcsCase -> documents.findById(sourceId).orElseThrow().setFileName("Amended witness.pdf"));
        flags.update(flags.flag(FeatureFlag.CASE_BUNDLE_VIEW.key()).variationForAll(true));
        render(reference);
        assertThat(text(latest(reference))).contains("Amended witness.pdf");

        event(reference, pcsCase -> documents.deleteById(sourceId));
        render(reference);
        assertThat(text(latest(reference))).doesNotContain("Amended witness.pdf").doesNotContain("Content of");

        // Versions replaced within the last day stay in the case data, newest first, so CDAM keeps serving them.
        assertThat(view(reference, "judge").getCaseBundles()).extracting(bundle -> bundle.getValue().getDocumentUrl())
            .containsExactlyElementsOf(versions(reference).stream().map(CaseBundleEntity::getUrl).toList())
            .allSatisfy(url -> assertThat(events.documents().stored()).extracting(Document::getUrl).contains(url));

        // A day after being replaced, a version is no longer served, so pages removed from the case go with it.
        jdbc.update("update case_bundles set created_at = created_at - interval '25 hours' where case_id = ?",
                    pcsCases.findByCaseReference(reference).orElseThrow().getId());
        assertThat(view(reference, "judge").getCaseBundles()).extracting(bundle -> bundle.getValue().getDocumentUrl())
            .containsExactly(latest(reference).getUrl());
    }

    @Test
    void deletesBundlesADayAfterTheyAreReplaced() throws Exception {
        long reference = issued();
        render(reference);
        addEvidence(reference, "Second.pdf");
        addEvidence(reference, "Third.pdf");
        List<CaseBundleEntity> made = versions(reference);
        final CaseBundleEntity third = made.get(0);
        final CaseBundleEntity second = made.get(1);
        final CaseBundleEntity first = made.get(2);

        // The second is over a day old but was only just replaced, so a judge may still be reading it.
        age(first, 50);
        age(second, 25);
        cleanup.deleteReplacedBundles();
        assertThat(ids(reference)).containsExactly(third.getId(), second.getId());
        assertThat(isStored(first)).isFalse();
        assertThat(isStored(second)).isTrue();

        // However old the latest is, it stays. A document already gone does not keep its row.
        age(third, 25);
        events.documents().delete(stored(second));
        cleanup.deleteReplacedBundles();
        assertThat(ids(reference)).containsExactly(third.getId());
        assertThat(isStored(third)).isTrue();
    }

    @Test
    void retriesABundleItCouldNotDeleteWithoutStoppingTheOthers() throws Exception {
        long reference = issued();
        render(reference);
        addEvidence(reference, "Second.pdf");
        addEvidence(reference, "Third.pdf");
        List<CaseBundleEntity> made = versions(reference);
        made.forEach(bundle -> age(bundle, 25));
        CaseBundleEntity failing = made.get(2);
        doThrow(new IllegalStateException("CDAM is down")).doCallRealMethod()
            .when(documentStore).deleteDocument(failing.getUrl());

        cleanup.deleteReplacedBundles();
        assertThat(ids(reference)).containsExactly(made.get(0).getId(), failing.getId());

        cleanup.deleteReplacedBundles();
        assertThat(ids(reference)).containsExactly(made.get(0).getId());
        assertThat(isStored(failing)).isFalse();
    }

    @Test
    void issuingACounterclaimAddsItsPreviouslyHiddenDocuments() throws Exception {
        long reference = issued();
        event(reference, pcsCase -> {
            var counterclaim = CounterClaimEntity.builder().party(pcsCase.getParties().iterator().next())
                .status(CounterClaimState.PENDING_COUNTER_CLAIM_ISSUED).build();
            pcsCase.addCounterClaim(counterclaim);
            var source = document("Counterclaim.pdf", CaseFileCategory.STATEMENTS_OF_CASE, LocalDate.of(2026, 1, 1));
            source.setCounterClaim(counterclaim);
            pcsCase.addDocuments(List.of(source));
        });
        render(reference);
        assertThat(text(latest(reference))).doesNotContain("Counterclaim.pdf");

        event(reference, pcsCase -> pcsCase.getCounterClaims().getFirst()
            .setStatus(CounterClaimState.COUNTER_CLAIM_ISSUED));
        render(reference);

        assertThat(text(latest(reference))).contains("Counterclaim.pdf");
    }

    @Test
    void includesAnIssuedCounterclaimsUploadSavedWithOnlyItsUrl() throws Exception {
        long reference = issued();
        event(reference, pcsCase -> {
            var counterclaim = CounterClaimEntity.builder().party(pcsCase.getParties().iterator().next())
                .status(CounterClaimState.COUNTER_CLAIM_ISSUED).build();
            pcsCase.addCounterClaim(counterclaim);
            // As a defendant's counterclaim attachments are saved: the DM Store URL, no document id.
            var upload = document("Legal aid certificate CC1.pdf", CaseFileCategory.STATEMENTS_OF_CASE,
                                  LocalDate.of(2026, 1, 1));
            upload.setDocumentId(null);
            upload.setCounterClaim(counterclaim);
            pcsCase.addDocuments(List.of(upload));
        });
        render(reference);

        assertThat(text(latest(reference))).contains("Legal aid certificate CC1.pdf");
    }

    @Test
    void rendersInBackgroundButOnlyTargetedBundleReadersReceiveBundleFields() throws Exception {
        long reference = issued();
        event(reference, pcsCase -> pcsCase.addDocuments(List.of(
            document("Background.pdf", CaseFileCategory.EVIDENCE, LocalDate.of(2026, 1, 1)))));
        render(reference);

        var allowed = events.registerActor("Selected", "Judge", "caseworker-pcs", "judge");
        final var other = events.registerActor("Other", "Judge", "caseworker-pcs", "judge");
        var admin = events.registerActor("Selected", "Admin", "caseworker-pcs", "hearing-centre-admin");
        assertThat(events.view(reference, allowed).getCaseBundles()).isNull();
        String originalTitle = events.view(reference, allowed).getCaseTitleMarkdown();
        assertThat(originalTitle).doesNotContain("/documentsv2/");

        flags.update(flags.flag(FeatureFlag.CASE_BUNDLE_VIEW.key()).clearTargets().variationForAll(false)
            .variationForUser(allowed.uid(), true).variationForUser(admin.uid(), true));
        PCSCase visible = events.view(reference, allowed);
        assertThat(visible.getCaseBundles()).isNotEmpty();
        assertThat(visible.getCaseTitleMarkdown())
            .contains("href=\"/documentsv2/" + latest(reference).getDocumentId() + "/binary\"")
            .contains("target=\"_blank\" rel=\"noopener noreferrer\"")
            .contains("Whole file download (opens in new tab)");
        assertThat(events.view(reference, other).getCaseBundles()).isNull();
        assertThat(events.view(reference, other).getCaseTitleMarkdown()).isEqualTo(originalTitle);
        assertThat(events.view(reference, admin).getCaseBundles()).isNotEmpty();

        flags.update(flags.flag(FeatureFlag.CASE_BUNDLE_VIEW.key()).clearTargets().variationForAll(false));
        assertThat(events.view(reference, allowed).getCaseBundles()).isNull();
        assertThat(events.view(reference, allowed).getCaseTitleMarkdown()).isEqualTo(originalTitle);
    }

    /**
     * An issued case after its first event. The fixture seeds cases without an event, as no real case is made, so
     * nothing has built its bundle until an event runs.
     */
    @Test
    void redoingTheBundlesGivesACaseWithoutOneItsBundle() throws Exception {
        long reference = issued();
        // As if the case predated bundling.
        jdbc.update("delete from bundling.doc_job where case_reference = ?", reference);

        assertThat(redo(reference)).isEqualTo(CaseJobOutcome.applied());
        render(reference);
        // Up to date now, so a second run skips the case.
        assertThat(redo(reference)).isEqualTo(CaseJobOutcome.skipped());

        assertThat(versions(reference)).singleElement()
            .satisfies(bundle -> assertThat(bundle.getCaseRevision()).isEqualTo(caseRevision(reference)));
    }

    @Test
    void redoingTheBundlesQueuesBehindCaseEventsUntilTheCaseHasAnEvent() {
        long reference = issued();
        jdbc.update("delete from bundling.doc_job where case_reference = ?", reference);

        assertThat(redo(reference)).isEqualTo(CaseJobOutcome.applied());
        assertThat(priority(reference)).isEqualTo(1);

        // An event that leaves the bundle as it is still moves the case's pending rebuild forward.
        event(reference, pcsCase -> { });
        assertThat(priority(reference)).isEqualTo(0);
    }

    @Test
    void redoingABundleAtTheSameRevisionReplacesIt() throws Exception {
        long reference = issued();
        render(reference);
        final CaseBundleEntity first = latest(reference);
        // As if the bundle were last rendered by an SDK with an older rendering version.
        jdbc.update("update bundling.doc_rendered set fingerprint = gen_random_uuid() where case_reference = ?",
                    reference);

        assertThat(redo(reference)).isEqualTo(CaseJobOutcome.applied());
        render(reference);

        CaseBundleEntity second = latest(reference);
        assertThat(second.getCaseRevision()).isEqualTo(first.getCaseRevision());
        assertThat(ids(reference)).containsExactly(second.getId(), first.getId());
        flags.update(flags.flag(FeatureFlag.CASE_BUNDLE_VIEW.key()).variationForAll(true));
        assertThat(orderBundle(reference).id()).isEqualTo(second.getDocumentId());

        // The first was only just replaced, so a judge may still be reading it.
        age(first, 50);
        cleanup.deleteReplacedBundles();
        assertThat(ids(reference)).containsExactly(second.getId(), first.getId());

        age(second, 25);
        cleanup.deleteReplacedBundles();
        assertThat(ids(reference)).containsExactly(second.getId());
        assertThat(isStored(first)).isFalse();
        assertThat(isStored(second)).isTrue();
    }

    private int priority(long reference) {
        return jdbc.queryForObject("select priority from bundling.doc_job where case_reference = ?", Integer.class,
                                   reference);
    }

    private CaseJobOutcome redo(long reference) {
        return transaction.execute(status -> redo.apply(new CaseMetadata(reference, "PCS", "CASE_ISSUED")));
    }

    private long issued() {
        long reference = cases.issue();
        event(reference, pcsCase -> { });
        return reference;
    }

    private void event(long reference, Consumer<PcsCaseEntity> change) {
        systemEvents.execute(reference, UUID.randomUUID(), context -> {
            change.accept(pcsCases.findByCaseReference(reference).orElseThrow());
            return SystemEventResult.withoutStateTransition("bundleTestChange", "Bundle test change");
        });
    }

    /** Runs the worker until the case's bundle has nothing left to render. */
    private void render(long reference) {
        await().atMost(Duration.ofSeconds(60)).pollInterval(Duration.ofMillis(50)).until(() -> {
            worker.worker().poll();
            return jdbc.queryForObject("select count(*) from bundling.doc_job where case_reference = ?",
                Integer.class, reference) == 0;
        });
    }

    private long caseRevision(long reference) {
        return jdbc.queryForObject("select case_revision from ccd.case_data where reference = ?", Long.class,
                                   reference);
    }

    private List<CaseBundleEntity> versions(long reference) {
        return versions.findByCaseIdOrderByCaseRevisionDescCreatedAtDesc(
            pcsCases.findByCaseReference(reference).orElseThrow().getId());
    }

    private CaseBundleEntity latest(long reference) {
        return versions(reference).getFirst();
    }

    private List<UUID> ids(long reference) {
        return versions(reference).stream().map(CaseBundleEntity::getId).toList();
    }

    private void addEvidence(long reference, String filename) {
        event(reference, pcsCase -> pcsCase.addDocuments(List.of(
            document(filename, CaseFileCategory.EVIDENCE, LocalDate.of(2026, 1, 1)))));
        render(reference);
    }

    private void age(CaseBundleEntity version, int hours) {
        jdbc.update("update case_bundles set created_at = now() - make_interval(hours => ?) where id = ?",
                    hours, version.getId());
    }

    private boolean isStored(CaseBundleEntity version) {
        return events.documents().stored().stream().anyMatch(stored -> stored.getUrl().equals(version.getUrl()));
    }

    private Document stored(CaseBundleEntity version) {
        return events.documents().stored().stream().filter(document -> document.getUrl().equals(version.getUrl()))
            .findFirst().orElseThrow();
    }

    private String text(CaseBundleEntity version) throws IOException {
        return text(stored(version));
    }

    private String text(Document document) throws IOException {
        try (PDDocument pdf = Loader.loadPDF(events.documents().content(document))) {
            return new PDFTextStripper().getText(pdf);
        }
    }

    private OrderStart.CaseBundle orderBundle(long reference) {
        return events.external(reference, MakeOrder.MAKE_ORDER)
            .as(events.registerActor("Bundle", "Reader", "caseworker-pcs", "judge")).start().caseContext().caseBundle();
    }

    private PCSCase view(long reference, String role) {
        return events.view(reference, events.registerActor("Bundle", "Reader", "caseworker-pcs", role));
    }

    @lombok.SneakyThrows
    private DocumentEntity document(String filename, CaseFileCategory category, LocalDate date) {
        Document stored = events.documents().store(filename, "application/pdf", pdf("Content of " + filename));
        UUID id = UUID.fromString(stored.getUrl().substring(stored.getUrl().lastIndexOf('/') + 1));
        return DocumentEntity.builder().documentId(id).url(stored.getUrl()).binaryUrl(stored.getBinaryUrl())
            .fileName(filename).contentType("application/pdf").categoryId(category.getId()).issueDate(date)
            .type(DocumentType.WITNESS_STATEMENT).build();
    }

    private static byte[] pdf(String text) throws IOException {
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream content = new PDPageContentStream(document, page)) {
                content.beginText();
                content.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                content.newLineAtOffset(72, 700);
                content.showText(text);
                content.endText();
            }
            document.save(out);
            return out.toByteArray();
        }
    }
}

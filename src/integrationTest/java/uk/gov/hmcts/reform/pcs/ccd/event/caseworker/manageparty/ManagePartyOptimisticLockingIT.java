package uk.gov.hmcts.reform.pcs.ccd.event.caseworker.manageparty;

import com.google.common.collect.ImmutableSet;
import jakarta.persistence.EntityManager;
import org.hibernate.StaleObjectStateException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CaseDetails;
import uk.gov.hmcts.ccd.sdk.api.callback.MidEvent;
import uk.gov.hmcts.ccd.sdk.testing.CcdEventTestSupport;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.ccd.sdk.type.DynamicList;
import uk.gov.hmcts.ccd.sdk.type.DynamicListElement;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.ManagePartyOptions;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.PartyType;
import uk.gov.hmcts.reform.pcs.ccd.domain.caseworker.UpdatePartyDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.PartyAccessCodeEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.ccd.page.caseworker.manageparty.ManagePartyOptionsPage;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyAccessCodeRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.PartyRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.service.caseworker.manageparty.UpdatePartyService;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.IssuedCases;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import javax.sql.DataSource;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@PcsCcdEventTest
class ManagePartyOptimisticLockingIT extends AbstractPostgresContainerIT {

    @Autowired
    private CcdEventTestSupport<PCSCase, State> events;
    @Autowired
    private IssuedCases cases;
    @Autowired
    private PcsCaseService pcsCases;
    @Autowired
    private PartyRepository parties;
    @Autowired
    private UpdatePartyService updatePartyService;
    @Autowired
    private PartyAccessCodeRepository accessCodes;
    @Autowired
    private ManagePartyOptionsPage optionsPage;
    @Autowired
    private TransactionTemplate transaction;
    @Autowired
    private JdbcTemplate jdbc;
    @Autowired
    private DataSource dataSource;
    @Autowired
    private EntityManager entityManager;

    private CcdEventTestSupport.Actor staff;
    private CcdEventTestSupport.Actor otherStaff;
    private long reference;
    private UUID firstDefendant;
    private UUID secondDefendant;

    @BeforeEach
    void setUp() {
        reference = cases.issue();
        cases.update(reference, pcsCase -> {
            PartyEntity defendant = PartyEntity.builder().firstName("Another").lastName("Defendant").build();
            pcsCase.addParty(defendant);
            pcsCase.getClaims().getFirst().addParty(defendant, PartyRole.DEFENDANT);
            PartyEntity claimant = PartyEntity.builder().orgName("Another Claimant").build();
            pcsCase.addParty(claimant);
            pcsCase.getClaims().getFirst().addParty(claimant, PartyRole.CLAIMANT);
        });
        var defendants = partyIds(PartyRole.DEFENDANT);
        firstDefendant = defendants.getFirst();
        secondDefendant = defendants.getLast();
        staff = events.registerActor("First", "Caseworker", "caseworker-pcs");
        otherStaff = events.registerActor("Second", "Caseworker", "caseworker-pcs");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void differentDefendantsCanBeSavedFromTheSameCaseRevision(boolean sameCaseworker) {
        var first = editing(firstDefendant, staff, details -> details.setEmail("first@test.com"));
        var second = editing(secondDefendant, sameCaseworker ? staff : otherStaff,
                             details -> details.setEmail("second@test.com"));

        first.submitExpectingSuccess();
        second.submitExpectingSuccess();

        assertThat(stored(firstDefendant).getEmailAddress()).isEqualTo("first@test.com");
        assertThat(stored(secondDefendant).getEmailAddress()).isEqualTo("second@test.com");
        assertThat(events.history(reference)).hasSize(2);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void secondEditToTheSameDefendantReturnsAConflict(boolean sameCaseworker) {
        var first = editing(firstDefendant, staff, details -> details.setEmail("first@test.com"));
        var second = editing(firstDefendant, sameCaseworker ? staff : otherStaff,
                             details -> details.setEmail("overwritten@test.com"));

        first.submitExpectingSuccess();
        second.submitExpectingFailure(409);

        assertThat(stored(firstDefendant).getEmailAddress()).isEqualTo("first@test.com");
        assertThat(events.history(reference)).hasSize(1);
        editing(firstDefendant, staff, details -> details.setEmail("fresh@test.com")).submitExpectingSuccess();
        assertThat(stored(firstDefendant).getEmailAddress()).isEqualTo("fresh@test.com");
    }

    @Test
    void addressOnlyUpdatesAlsoRejectTheOtherBrowsersStaleEdit() {
        var first = editing(firstDefendant, staff, details -> details.getAddress().setAddressLine1("2 New Street"));
        var second = editing(firstDefendant, otherStaff, details -> details.setEmail("overwritten@test.com"));

        first.submitExpectingSuccess();
        second.submitExpectingFailure(409);

        String address = transaction.execute(status -> parties.findById(firstDefendant).orElseThrow()
            .getAddress().getAddressLine1());
        assertThat(address).isEqualTo("2 New Street");
        assertThat(stored(firstDefendant).getEmailAddress()).isNullOrEmpty();
        assertThat(events.history(reference)).hasSize(1);
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void partyEditsAndCaseNotesCanBothBeSaved(boolean noteFirst) {
        var party = editing(firstDefendant, staff, details -> details.setEmail("updated@test.com"));
        long revision = jdbc.queryForObject(
            "SELECT case_revision FROM ccd.case_data WHERE reference = ?", Long.class, reference);
        var note = events.event(reference, "addCaseNote", PCSCase.builder().note("An unrelated case note").build())
            .as(otherStaff).atRevision(revision);

        if (noteFirst) {
            note.submitExpectingSuccess();
            party.submitExpectingSuccess();
        } else {
            party.submitExpectingSuccess();
            note.submitExpectingSuccess();
        }

        assertThat(stored(firstDefendant).getEmailAddress()).isEqualTo("updated@test.com");
        assertThat(events.view(reference, staff).getCaseNotes()).singleElement()
            .satisfies(value -> assertThat(value.getValue().getNote()).isEqualTo("An unrelated case note"));
    }

    @ParameterizedTest
    @EnumSource(value = PartyRole.class, names = {"CLAIMANT", "DEFENDANT"})
    void simultaneousRemovalsCannotRemoveTheLastPartyWithTheSameRole(PartyRole role) throws Exception {
        var candidates = partyIds(role);
        if (role == PartyRole.DEFENDANT) {
            cases.update(reference, pcsCase -> pcsCase.getParties().stream()
                .filter(party -> candidates.contains(party.getId()))
                .forEach(party -> {
                    party.setIdamId(UUID.randomUUID().toString());
                    accessCodes.save(PartyAccessCodeEntity.builder().pcsCase(pcsCase).partyId(party.getId())
                        .role(PartyRole.DEFENDANT).code("CODE_" + party.getId()).build());
                }));
        }
        var first = removing(candidates.getFirst(), staff);
        var second = removing(candidates.getLast(), otherStaff);
        var ready = new CountDownLatch(2);
        var submit = new CountDownLatch(1);

        // Both users opened removal while both parties existed. The SDK locks the case row before
        // entering either submit handler, so the second validation must see the first removal.
        try (var executor = Executors.newFixedThreadPool(2)) {
            var firstResult = executor.submit(() -> {
                ready.countDown();
                assertThat(submit.await(10, SECONDS)).isTrue();
                return first.submit();
            });
            var secondResult = executor.submit(() -> {
                ready.countDown();
                assertThat(submit.await(10, SECONDS)).isTrue();
                return second.submit();
            });
            assertThat(ready.await(10, SECONDS)).isTrue();
            submit.countDown();
            var results = List.of(firstResult.get(30, SECONDS), secondResult.get(30, SECONDS));
            assertThat(results).filteredOn(CcdEventTestSupport.Accepted.class::isInstance).hasSize(1);
            assertThat(results).filteredOn(CcdEventTestSupport.Failed.class::isInstance).singleElement()
                .satisfies(result -> assertThat(((CcdEventTestSupport<?, ?>.Failed) result).status()).isEqualTo(409));
        } finally {
            submit.countDown();
        }

        var remaining = candidates.stream().map(this::stored).filter(party -> !party.isRemoved()).toList();
        assertThat(remaining).hasSize(1);
        assertThat(events.history(reference)).hasSize(1);
        if (role == PartyRole.DEFENDANT) {
            assertThat(remaining.getFirst().getIdamId()).isNotNull();
            assertThat(jdbc.queryForList("""
                SELECT party_id FROM public.party_access_code
                WHERE case_id = (SELECT id FROM public.pcs_case WHERE case_reference = ?)
                """, UUID.class, reference)).containsExactly(remaining.getFirst().getId());
        }
    }

    @Test
    void hibernateInitialisesAndIncrementsOnlyTheChangedPartysVersion() {
        assertThat(stored(firstDefendant).getVersion()).isZero();
        assertThat(stored(secondDefendant).getVersion()).isZero();

        editing(firstDefendant, staff, details -> details.setEmail("updated@test.com")).submitExpectingSuccess();

        assertThat(stored(firstDefendant).getVersion()).isEqualTo(1);
        assertThat(stored(secondDefendant).getVersion()).isZero();
    }

    @Test
    void hibernateRejectsAnEntitySavedFromAStaleTransaction() {
        PartyEntity first = stored(firstDefendant);
        PartyEntity second = stored(firstDefendant);
        first.setEmailAddress("first@test.com");
        second.setEmailAddress("overwritten@test.com");
        parties.saveAndFlush(first);

        assertThatThrownBy(() -> parties.saveAndFlush(second)).isInstanceOf(OptimisticLockingFailureException.class);
        assertThat(stored(firstDefendant).getEmailAddress()).isEqualTo("first@test.com");
    }

    @Test
    void hibernateRejectsAnUpdateWhenAnotherTransactionChangedTheCachedParty() {
        var otherTransaction = new TransactionTemplate(transaction.getTransactionManager());
        otherTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);

        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            PartyEntity cachedParty = parties.findById(firstDefendant).orElseThrow();
            Integer formVersion = cachedParty.getVersion();

            otherTransaction.executeWithoutResult(otherStatus -> {
                PartyEntity concurrentParty = parties.findById(firstDefendant).orElseThrow();
                concurrentParty.setEmailAddress("first@test.com");
                parties.saveAndFlush(concurrentParty);
            });

            // The lookup still returns the cached version, so the form-version comparison will pass.
            assertThat(parties.findById(firstDefendant).orElseThrow()).isSameAs(cachedParty);
            assertThat(cachedParty.getVersion()).isEqualTo(formVersion);
            UpdatePartyDetails details = UpdatePartyDetails.builder()
                .partyToUpdate(DynamicList.builder()
                    .value(DynamicListElement.builder().code(firstDefendant).build()).build())
                .partyVersion(formVersion)
                .partyType(PartyType.DEFENDANT)
                .dateOfBirth(Optional.empty())
                .email("overwritten@test.com")
                .build();

            updatePartyService.updateParty(details, reference);
        }))
            .isInstanceOf(OptimisticLockingFailureException.class)
            .hasCauseInstanceOf(StaleObjectStateException.class);

        assertThat(stored(firstDefendant).getEmailAddress()).isEqualTo("first@test.com");
    }

    @ParameterizedTest
    @ValueSource(booleans = {true, false})
    void migrationBackfillsNullVersionsAndPreservesExistingVersions(boolean deferredTrigger) {
        transaction.executeWithoutResult(status -> {
            // Reproduce the old schema and data; roll back all DDL and data after this test.
            jdbc.execute("ALTER TABLE public.party ALTER COLUMN version DROP NOT NULL, "
                             + "ALTER COLUMN version DROP DEFAULT");
            jdbc.update("UPDATE public.party SET version = NULL WHERE id = ?", firstDefendant);
            jdbc.update("UPDATE public.party SET version = 7 WHERE id = ?", secondDefendant);

            if (deferredTrigger) {
                jdbc.execute("""
                    CREATE FUNCTION pg_temp.check_party_version() RETURNS trigger LANGUAGE plpgsql AS $$
                    BEGIN
                        IF NEW.version IS NULL THEN
                            RAISE EXCEPTION 'Party version must be set';
                        END IF;
                        RETURN NEW;
                    END
                    $$
                    """);
                jdbc.execute("""
                    CREATE CONSTRAINT TRIGGER check_party_version
                    AFTER UPDATE ON public.party DEFERRABLE INITIALLY DEFERRED
                    FOR EACH ROW EXECUTE FUNCTION pg_temp.check_party_version()
                    """);
            }

            new ResourceDatabasePopulator(new ClassPathResource(
                    "db/migration/V084__party_optimistic_locking.sql")).execute(dataSource);

            assertThat(stored(firstDefendant).getVersion()).isZero();
            assertThat(stored(secondDefendant).getVersion()).isEqualTo(7);
            var column = jdbc.queryForMap("""
                SELECT is_nullable, column_default FROM information_schema.columns
                WHERE table_schema = 'public' AND table_name = 'party' AND column_name = 'version'
                """);
            assertThat(column).containsEntry("is_nullable", "NO").containsEntry("column_default", "0");
            PartyEntity backfilled = parties.findById(firstDefendant).orElseThrow();
            backfilled.setEmailAddress("backfilled@test.com");
            parties.saveAndFlush(backfilled);
            assertThat(backfilled.getVersion()).isEqualTo(1);
            status.setRollbackOnly();
        });
    }

    @Test
    void hibernateDoesNotInitialiseAnExistingNullVersionWhenReadingOrUpdating() {
        assertThatThrownBy(() -> transaction.executeWithoutResult(status -> {
            jdbc.execute("ALTER TABLE public.party ALTER COLUMN version DROP NOT NULL");
            jdbc.update("UPDATE public.party SET version = NULL WHERE id = ?", firstDefendant);

            PartyEntity legacyParty = parties.findById(firstDefendant).orElseThrow();
            assertThat(legacyParty.getVersion()).isNull();
            legacyParty.setEmailAddress("legacy@test.com");

            entityManager.flush();
        })).isInstanceOf(NullPointerException.class);
    }

    private List<UUID> partyIds(PartyRole role) {
        return transaction.execute(status -> pcsCases.loadCase(reference).getClaims().getFirst()
            .getClaimParties().stream().filter(party -> party.getRole() == role)
            .map(party -> party.getParty().getId()).toList());
    }

    private PartyEntity stored(UUID id) {
        return transaction.execute(status -> parties.findById(id).orElseThrow());
    }

    private CcdEventTestSupport<PCSCase, State>.EventSubmission removing(UUID id, CcdEventTestSupport.Actor actor) {
        var started = events.start(reference, "manageParties").as(actor).startExpectingSuccess();
        PCSCase form = started.caseData();
        form.getFeatureFlags().setRelease1dot4Enabled(VerticalYesNo.YES);
        form.getAddPartyDetails().setManagePartyOptions(ManagePartyOptions.REMOVE_PARTY);
        form.getRemovePartyDetails().getPartyToRemove().setValue(DynamicListElement.builder().code(id).build());
        form.getRemovePartyDetails().setRemoveSelectedParty(YesOrNo.YES);
        return started.submitting(form);
    }

    private CcdEventTestSupport<PCSCase, State>.EventSubmission editing(
        UUID id, CcdEventTestSupport.Actor actor, Consumer<UpdatePartyDetails> change) {
        var started = events.start(reference, "manageParties").as(actor).startExpectingSuccess();
        PCSCase form = started.caseData();
        form.getAddPartyDetails().setManagePartyOptions(ManagePartyOptions.UPDATE);
        form.getUpdatePartyDetails().getPartyToUpdate().setValue(DynamicListElement.builder().code(id).build());
        selectParty(form);
        form.getUpdatePartyDetails().setAddress(AddressUK.builder()
            .addressLine1("1 Test Street").postTown("London").postCode("W3 7RX").build());
        change.accept(form.getUpdatePartyDetails());
        return started.submitting(form);
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void selectParty(PCSCase form) {
        var config = new ConfigBuilderImpl<>(new ResolvedCCDConfig<>(
            PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of()));
        var event = config.decentralisedEvent("manageParties", null).forAllStates();
        optionsPage.addTo(new PageBuilder(event));
        MidEvent<PCSCase, State> callback = config.build().getEvents().get("manageParties")
            .getFields().getPagesToMidEvent().get("managePartyOptions");
        transaction.executeWithoutResult(status -> {
            var response = callback.handle(CaseDetails.<PCSCase, State>builder()
                .id(reference).data(form).build(), null);
            assertThat(response.getErrors()).isNullOrEmpty();
        });
    }
}

package uk.gov.hmcts.reform.pcs.ccd.event;

import com.google.common.collect.ImmutableSet;
import uk.gov.hmcts.ccd.sdk.ConfigBuilderImpl;
import uk.gov.hmcts.ccd.sdk.ResolvedCCDConfig;
import uk.gov.hmcts.ccd.sdk.api.CCDConfig;
import uk.gov.hmcts.ccd.sdk.api.Event;
import uk.gov.hmcts.ccd.sdk.api.EventPayload;
import uk.gov.hmcts.ccd.sdk.api.Field;
import uk.gov.hmcts.ccd.sdk.api.Field.FieldBuilder;
import uk.gov.hmcts.ccd.sdk.api.FieldCollection.FieldCollectionBuilder;
import uk.gov.hmcts.ccd.sdk.api.Permission;
import uk.gov.hmcts.ccd.sdk.api.callback.Submit;
import uk.gov.hmcts.ccd.sdk.api.callback.SubmitResponse;
import uk.gov.hmcts.reform.pcs.ccd.ShowConditions;
import uk.gov.hmcts.reform.pcs.ccd.accesscontrol.UserRole;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.State;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

public abstract class BaseEventTest {

    protected static final long TEST_CASE_REFERENCE = 1234L;

    protected Event<PCSCase, UserRole, State> configuredEvent;

    protected void setEventUnderTest(CCDConfig<PCSCase, State, UserRole> eventUnderTest) {
        configuredEvent = getEvent(buildEventConfig(eventUnderTest));
    }

    protected PCSCase callStartHandler(PCSCase caseData) {
        if (getConfiguredEvent().isExternal()) {
            throw new IllegalStateException("This is an external event - use callExternalStartHandler(...) instead");
        }

        EventPayload<PCSCase, State> eventPayload = new EventPayload<>(TEST_CASE_REFERENCE, caseData, null);
        return (PCSCase) getConfiguredEvent().start(eventPayload, null, null);
    }

    protected Object callExternalStartHandler(PCSCase caseData) {
        if (!getConfiguredEvent().isExternal()) {
            throw new IllegalStateException("This is not an external event - use callStartHandler(...) instead");
        }

        EventPayload<PCSCase, State> eventPayload = new EventPayload<>(TEST_CASE_REFERENCE, caseData, null);
        return getConfiguredEvent().start(eventPayload, null, null);
    }

    protected String getDisplayContextParameter(String caseFieldId) {
        return getEventFields()
            .filter(field -> caseFieldId.equals(field.getId()))
            .map(Field::getDisplayContextParameter)
            .findFirst()
            .orElseThrow(() -> new AssertionError("No field configured with ID " + caseFieldId));
    }

    protected List<String> getSubFieldIds(String parentCaseFieldId) {
        return getConfiguredEvent().getFields().getComplexFields().stream()
            .map(FieldCollectionBuilder::build)
            .filter(subFields -> parentCaseFieldId.equals(subFields.getRootFieldname()))
            .flatMap(subFields -> subFields.getFields().stream())
            .map(FieldBuilder::build)
            .map(field -> ((Field<?, ?, ?, ?>) field).getId())
            .toList();
    }

    protected List<String> getEventFieldIds() {
        return getEventFields()
            .map(Field::getId)
            .toList();
    }

    private Stream<Field<?, ?, ?, ?>> getEventFields() {
        return getConfiguredEvent().getFields().getFields().stream()
            .map(FieldBuilder::build)
            .map(field -> (Field<?, ?, ?, ?>) field);
    }

    protected SubmitResponse<State> callSubmitHandler(PCSCase caseData) {
        if (getConfiguredEvent().isExternal()) {
            throw new IllegalStateException("This is an external event - use callExternalSubmitHandler(...) instead");
        }

        EventPayload<PCSCase, State> eventPayload = new EventPayload<>(TEST_CASE_REFERENCE, caseData, null);
        Submit<PCSCase, State> submitHandler = getConfiguredEvent().getSubmitHandler();
        return submitHandler.submit(eventPayload);
    }

    protected SubmitResponse<State> callExternalSubmitHandler(PCSCase caseData, Object payload) {
        if (!getConfiguredEvent().isExternal()) {
            throw new IllegalStateException("This is not an external event - use callSubmitHandler(...) instead");
        }

        EventPayload<PCSCase, State> eventPayload = new EventPayload<>(TEST_CASE_REFERENCE, caseData, null);
        return getConfiguredEvent().submit(eventPayload, payload, null);
    }

    protected void assertConfiguredShowConditions(String expectedShowCondition) {
        assertThat(getConfiguredEvent().getShowCondition())
            .isEqualTo(expectedShowCondition);
    }


    protected void assertConfiguredForStates(State... expectedStates) {
        assertThat(getConfiguredEvent().getPreState())
            .containsExactlyInAnyOrder(expectedStates);
    }

    protected void assertConfiguredAsNeverShow() {
        assertThat(getConfiguredEvent().getShowCondition())
            .isEqualTo(ShowConditions.NEVER_SHOW);
    }

    protected void assertGrants(UserRole userRole, Set<Permission> permissions) {
        assertThat(getConfiguredEvent().getGrants().asMap())
            .containsKey(userRole)
            .containsEntry(userRole, permissions);

    }

    private ResolvedCCDConfig<PCSCase, State, UserRole> buildEventConfig(
        CCDConfig<PCSCase, State, UserRole> eventConfig) {

        ConfigBuilderImpl<PCSCase, State, UserRole> configBuilder = createConfigBuilder();
        eventConfig.configureDecentralised(configBuilder);
        return configBuilder.build();
    }

    private ConfigBuilderImpl<PCSCase, State, UserRole> createConfigBuilder() {
        ResolvedCCDConfig<PCSCase, State, UserRole> initialCCDConfig
            = new ResolvedCCDConfig<>(PCSCase.class, State.class, UserRole.class, Map.of(), ImmutableSet.of());

        return new ConfigBuilderImpl<>(initialCCDConfig);
    }

    private Event<PCSCase, UserRole, State> getEvent(ResolvedCCDConfig<PCSCase, State, UserRole> resolvedCCDConfig) {
        Collection<Event<PCSCase, UserRole, State>> events = resolvedCCDConfig.getEvents().values();

        assertThat(events)
            .withFailMessage("There should be exactly 1 event configured")
            .hasSize(1);

        return events.iterator().next();
    }

    private Event<PCSCase, UserRole, State> getConfiguredEvent() {
        assertThat(configuredEvent)
            .withFailMessage("Call setEventUnderTest() before running any tests")
            .isNotNull();

        return configuredEvent;
    }

}

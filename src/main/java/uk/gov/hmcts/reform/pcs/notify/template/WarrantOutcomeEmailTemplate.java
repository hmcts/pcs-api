package uk.gov.hmcts.reform.pcs.notify.template;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import uk.gov.hmcts.reform.pcs.notify.PebbleEmailTemplate;

@RequiredArgsConstructor
@Getter
public enum WarrantOutcomeEmailTemplate implements PebbleEmailTemplate {

    WARRANT_OUTCOME_WITHDRAWN(
        "Warrant withdrawn", "Warant wedi'i dynnu'n Ùl",
        "enforcement/warrant-outcome/warrant-withdrawn"
    ),
    WARRANT_OUTCOME_SUSPENDED(
        "Your warrant of possession has been suspended", "Mae eich warant meddiannu wedi'i atal",
        "enforcement/warrant-outcome/warrant-suspended"
    ),
    WARRANT_OUTCOME_NO_REPLY_ADDITIONAL_INFO(
        "Your warrant has been closed", "Mae eich warant wedi'i gau",
        "enforcement/warrant-outcome/no-reply-to-request-additional-info"
    ),
    WARRANT_OUTCOME_EVICTION_UNSUCCESSFUL_OTHER(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/eviction-unsuccessful-other"
    ),
    WARRANT_OUTCOME_NO_CLAIMANT_OR_AGENT(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/no-claimant-or-agent"
    ),
    WARRANT_OUTCOME_ISSUED_IN_ERROR(
        "A warrant was issued in error", "Cafodd warant ei gyhoeddi mewn camgymeriad",
        "enforcement/warrant-outcome/warrant-issued-in-error"
    ),
    WARRANT_OUTCOME_EXPIRED(
        "Your warrant has expired", "Mae eich warant wedi dod i ben",
        "enforcement/warrant-outcome/warrant-expired"
    ),
    WARRANT_OUTCOME_UNABLE_TO_GAIN_ACCESS(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/unable-to-gain-access"
    ),
    WARRANT_OUTCOME_EVICTION_NOT_CONFIRMED(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/eviction-not-confirmed"
    ),
    WARRANT_OUTCOME_NO_LOCKSMITH_ARRANGED(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/no-locksmith-arranged"
    ),
    WARRANT_OUTCOME_NO_ANIMAL_HANDLER_ARRANGED(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/no-animal-handler-arranged"
    ),
    WARRANT_OUTCOME_REOPENED(
        "Your warrant has been reopened", "Mae eich warant wedi'i ail-agor",
        "enforcement/warrant-outcome/warrant-reopened"
    ),
    WARRANT_OUTCOME_CLAIMANT_ADVISED_BREATHING_SPACE(
        "Eviction will not be carried out", "Ni fydd troi allan yn digwydd",
        "enforcement/warrant-outcome/claimant-advised-breathing-space"
    ),
    WARRANT_OUTCOME_APPLICATION_UNSUCCESSFUL(
        "A decision has been made on the other party’s application", "Gwnaed penderfyniad ar gais y parti arall",
        "enforcement/warrant-outcome/application-unsuccessful"
    ),
    WARRANT_OUTCOME_ADDITIONAL_INFORMATION_REQUEST(
        "Address for eviction could not be located",
        "Address for eviction could not be located / Ni ellir dod o hyd i'r cyfeiriad ar gyfer troi allan",
        "enforcement/warrant-outcome/additional-information-request"
    ),
    WARRANT_OUTCOME_OTHER_INTERIM_RETURN(
        "Your warrant of possession been updated", "Mae eich warant meddiannu wedi'i ddiweddaru",
        "enforcement/warrant-outcome/other-interim-return"
    ),
    WARRANT_OUTCOME_DEFENDANT_STATES_IN_BREATHING_SPACE(
        "Eviction will not be carried out", "Ni fydd troi allan yn digwydd",
        "enforcement/warrant-outcome/defendant-states-in-breathing-space"
    ),
    WARRANT_OUTCOME_NO_ANIMAL_HANDLER_BECAUSE_UNAWARE(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/no-animal-handler-because-unaware"
    ),
    WARRANT_OUTCOME_POLICE_DID_NOT_ATTEND(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/police-did-not-attend"
    ),
    WARRANT_OUTCOME_CHILDREN_UNATTENDED(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/children-unattended"
    ),
    WARRANT_OUTCOME_CROWDS_OR_PROTESTS(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/crowds-or-protests"
    ),
    WARRANT_OUTCOME_OBSTRUCTION_BY_DEFENDANTS(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/obstruction-by-defendants"
    ),
    WARRANT_OUTCOME_SAFEGUARDING_OR_VULNERABILITY(
        "Eviction not completed", "Troi allan heb ei gwblhau",
        "enforcement/warrant-outcome/safeguarding-or-vulnerability"
    );

    private final String englishSubject;
    private final String welshSubject;
    private final String bodyTemplatePath;

}

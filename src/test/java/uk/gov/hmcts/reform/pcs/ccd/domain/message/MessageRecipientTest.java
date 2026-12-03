package uk.gov.hmcts.reform.pcs.ccd.domain.message;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

@DisplayName("A judge's rank from their roles")
class MessageRecipientTest {

    static Stream<Arguments> ranks() {
        return Stream.of(
            arguments(List.of("judiciary", "judge", "circuit-judge"), Optional.of(MessageRecipient.CIRCUIT_JUDGE)),
            arguments(List.of("fee-paid-judge", "judge", "circuit-judge"),
                Optional.of(MessageRecipient.CIRCUIT_JUDGE)),
            arguments(List.of("fee-paid-judge", "judge"), Optional.of(MessageRecipient.DEPUTY_DISTRICT_JUDGE)),
            arguments(List.of("fee-paid-judge"), Optional.of(MessageRecipient.DEPUTY_DISTRICT_JUDGE)),
            arguments(List.of("judiciary", "judge"), Optional.of(MessageRecipient.DISTRICT_JUDGE)),
            arguments(List.of("judge", "leadership-judge"), Optional.of(MessageRecipient.DISTRICT_JUDGE)),
            arguments(List.of("judiciary"), Optional.empty())
        );
    }

    @ParameterizedTest
    @MethodSource("ranks")
    void givesTheRankTheRolesName(List<String> roles, Optional<MessageRecipient> rank) {
        assertThat(MessageRecipient.judgeOf(roles)).isEqualTo(rank);
    }
}

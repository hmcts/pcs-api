package uk.gov.hmcts.reform.pcs.hearings.service;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.entity.CasePartyFlagEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.FlagRefDataEntity;
import uk.gov.hmcts.reform.pcs.hearings.model.IndividualDetails;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class IndividualDetailsFlagMapperTest {

    private final IndividualDetailsFlagMapper underTest = new IndividualDetailsFlagMapper();

    @Test
    void shouldReturnEmptyDetailsWhenFlagsAreNull() {
        IndividualDetails result = underTest.map(null);

        assertThat(result.getVulnerableFlag()).isFalse();
        assertThat(result.getVulnerabilityDetails()).isNull();
        assertThat(result.getInterpreterLanguage()).isNull();
        assertThat(result.getReasonableAdjustments()).isNull();
        assertThat(result.getOtherReasonableAdjustmentDetails()).isNull();
    }

    @Test
    void shouldIgnoreInactiveFlags() {
        IndividualDetails result = underTest.map(List.of(
            flag("PF0002", "Vulnerable user", "Inactive", "comment", false),
            flag("RA0019", "Step free / wheelchair access", "Inactive", null, true),
            flag("SM0003", "Evidence by live link", "Inactive", "comment", true)
        ));

        assertThat(result.getVulnerableFlag()).isFalse();
        assertThat(result.getReasonableAdjustments()).isNull();
        assertThat(result.getOtherReasonableAdjustmentDetails()).isNull();
    }

    @Test
    void shouldIgnoreFlagsWithNullFlagCodeOrRefData() {
        CasePartyFlagEntity missingRefData = new CasePartyFlagEntity();
        missingRefData.setDefaultStatus("Active");

        CasePartyFlagEntity missingFlagCode = flag(null, "Unknown flag", "Active", "comment", true);

        IndividualDetails result = underTest.map(List.of(missingRefData, missingFlagCode));

        assertThat(result.getVulnerableFlag()).isFalse();
        assertThat(result.getReasonableAdjustments()).isNull();
        assertThat(result.getOtherReasonableAdjustmentDetails()).isNull();
    }

    @Nested
    class VulnerableUser {

        @Test
        void shouldSetVulnerableFlagAndDetailsWhenActiveWithComment() {
            IndividualDetails result = underTest.map(List.of(
                flag("PF0002", "Vulnerable user", "Active", "Anxious in court", false)
            ));

            assertThat(result.getVulnerableFlag()).isTrue();
            assertThat(result.getVulnerabilityDetails()).isEqualTo("Anxious in court");
        }

        @Test
        void shouldOmitVulnerabilityDetailsWhenNoComment() {
            IndividualDetails result = underTest.map(List.of(
                flag("PF0002", "Vulnerable user", "Active", null, false)
            ));

            assertThat(result.getVulnerableFlag()).isTrue();
            assertThat(result.getVulnerabilityDetails()).isNull();
        }

        @Test
        void shouldNeverIncludeVulnerableUserInOtherDetails() {
            IndividualDetails result = underTest.map(List.of(
                flag("PF0002", "Vulnerable user", "Active", "Anxious in court", false)
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails()).isNull();
        }
    }

    @Nested
    class InterpreterLanguage {

        @Test
        void shouldUseSpokenLanguageKeyWhenChosenFromList() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("PF0015", "Language Interpreter", "kor", "Korean", null)
            ));

            assertThat(result.getInterpreterLanguage()).isEqualTo("kor");
        }

        @Test
        void shouldUseSignLanguageKeyWhenChosenFromList() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("RA0042", "Sign Language Interpreter", "sign-sse", "Sign Supported English (SSE)", null)
            ));

            assertThat(result.getInterpreterLanguage()).isEqualTo("sign-sse");
        }

        @Test
        void shouldPreferSpokenLanguageWhenBothInterpretersChosenFromList() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("RA0042", "Sign Language Interpreter", "sign-sse", "Sign Supported English (SSE)", null),
                languageFlag("PF0015", "Language Interpreter", "kor", "Korean", null)
            ));

            assertThat(result.getInterpreterLanguage()).isEqualTo("kor");
        }

        @Test
        void shouldNotSetLanguageWhenEnteredManually() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("PF0015", "Language Interpreter", null, "Latin", null)
            ));

            assertThat(result.getInterpreterLanguage()).isNull();
        }

        @Test
        void shouldNotSetLanguageWhenInterpreterFlagHasAComment() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("PF0015", "Language Interpreter", "kor", "Korean", "interpreter comment")
            ));

            assertThat(result.getInterpreterLanguage()).isNull();
        }

        @Test
        void shouldIgnoreInactiveInterpreterFlag() {
            CasePartyFlagEntity inactive = languageFlag("PF0015", "Language Interpreter", "kor", "Korean", null);
            inactive.setDefaultStatus("Inactive");

            IndividualDetails result = underTest.map(List.of(inactive));

            assertThat(result.getInterpreterLanguage()).isNull();
        }
    }

    @Nested
    class ReasonableAdjustments {

        @Test
        void shouldIncludeHearingRelevantUncommentedRaAndSmCodesSorted() {
            IndividualDetails result = underTest.map(List.of(
                flag("SM0003", "Evidence by live link", "Active", null, true),
                flag("RA0046", "Visit to court or tribunal before the hearing", "Active", null, true),
                flag("RA0019", "Step free / wheelchair access", "Active", null, true)
            ));

            assertThat(result.getReasonableAdjustments()).containsExactly("RA0019", "RA0046", "SM0003");
        }

        @Test
        void shouldMoveCommentedFlagToOtherDetailsInsteadOfReasonableAdjustments() {
            IndividualDetails result = underTest.map(List.of(
                flag("RA0019", "Step free / wheelchair access", "Active", "adjustment comment", true)
            ));

            assertThat(result.getReasonableAdjustments()).isNull();
            assertThat(result.getOtherReasonableAdjustmentDetails())
                .isEqualTo("Reasonable Adjustments: Step free / wheelchair access (Comment: adjustment comment).");
        }

        @Test
        void shouldExcludeFlagsThatAreNotHearingRelevant() {
            boolean notHearingRelevant = false;

            IndividualDetails result = underTest.map(List.of(
                flag("RA0019", "Step free / wheelchair access", "Active", null, notHearingRelevant)
            ));

            assertThat(result.getReasonableAdjustments()).isNull();
        }

        @Test
        void shouldExcludeSignLanguageInterpreterFromReasonableAdjustmentCodes() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("RA0042", "Sign Language Interpreter", "sign-sse", "Sign Supported English (SSE)", null)
            ));

            assertThat(result.getReasonableAdjustments()).isNull();
            assertThat(result.getInterpreterLanguage()).isEqualTo("sign-sse");
        }
    }

    @Nested
    class OtherReasonableAdjustmentDetails {

        @Test
        void shouldGroupFlagsByCategorySortedByCodeWithComments() {
            IndividualDetails result = underTest.map(List.of(
                flag("PF0019", "Detained individual", "Active", null, false),
                flag("SM0003", "Evidence by live link", "Active", "special measure comment", true),
                flag("RA0046", "Visit to court or tribunal before the hearing", "Active", "adjustment comment", true),
                flag("PF0016", "Death of a Party", "Active", null, false)
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails()).isEqualTo(
                "Reasonable Adjustments: Visit to court or tribunal before the hearing (Comment: adjustment comment).\n"
                    + "Special Measures: Evidence by live link (Comment: special measure comment).\n"
                    + "Party Flags: Death of a Party, Detained individual."
            );
        }

        @Test
        void shouldOnlyIncludeRaAndSmFlagsThatHaveAComment() {
            IndividualDetails result = underTest.map(List.of(
                flag("RA0019", "Step free / wheelchair access", "Active", null, true),
                flag("SM0003", "Evidence by live link", "Active", null, true)
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails()).isNull();
        }

        @Test
        void shouldIncludePartyFlagsWithAndWithoutComments() {
            IndividualDetails result = underTest.map(List.of(
                flag("PF0019", "Detained individual", "Active", null, false),
                flag("PF0016", "Death of a Party", "Active", "Claimant deceased", false)
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails())
                .isEqualTo("Party Flags: Death of a Party (Comment: Claimant deceased), Detained individual.");
        }

        @Test
        void shouldNotListInterpreterChosenFromListWithoutComment() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("PF0015", "Language Interpreter", "kor", "Korean", null)
            ));

            assertThat(result.getInterpreterLanguage()).isEqualTo("kor");
            assertThat(result.getOtherReasonableAdjustmentDetails()).isNull();
        }

        @Test
        void shouldNotListSignLanguageInterpreterChosenFromListWithoutComment() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("RA0042", "Sign Language Interpreter", "sign-sse",
                    "Sign Supported English (SSE)", null)
            ));

            assertThat(result.getInterpreterLanguage()).isEqualTo("sign-sse");
            assertThat(result.getOtherReasonableAdjustmentDetails()).isNull();
        }

        @Test
        void shouldListInterpreterChosenFromListWithComment() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("PF0015", "Language Interpreter", "kor", "Korean", "interpreter comment")
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails()).isEqualTo(
                "Party Flags: Language Interpreter (Language selected: Korean, Comment: interpreter comment).");
        }

        @Test
        void shouldListManuallyEnteredLanguage() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("PF0015", "Language Interpreter", null, "Latin", null)
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails())
                .isEqualTo("Party Flags: Language Interpreter (Language entered: Latin).");
        }

        @Test
        void shouldListManuallyEnteredLanguageWithComment() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("PF0015", "Language Interpreter", null, "Latin", "interpreter comment")
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails()).isEqualTo(
                "Party Flags: Language Interpreter (Language entered: Latin, Comment: interpreter comment).");
        }

        @Test
        void shouldListSignLanguageInterpreterUnderReasonableAdjustmentsWhenTypedIn() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("RA0042", "Sign Language Interpreter", null, "Makaton", null),
                flag("PF0019", "Detained individual", "Active", null, false),
                flag("RA0019", "Step free / wheelchair access", "Active", "adjustment comment", true)
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails()).isEqualTo(
                "Reasonable Adjustments: Step free / wheelchair access (Comment: adjustment comment),"
                    + " Sign Language Interpreter (Language entered: Makaton).\n"
                    + "Party Flags: Detained individual.");
        }

        @Test
        void shouldListSignLanguageInterpreterUnderReasonableAdjustmentsWhenCommented() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("RA0042", "Sign Language Interpreter", "sign-sse",
                    "Sign Supported English (SSE)", "interpreter comment")
            ));

            assertThat(result.getInterpreterLanguage()).isNull();
            assertThat(result.getOtherReasonableAdjustmentDetails()).isEqualTo(
                "Reasonable Adjustments: Sign Language Interpreter"
                    + " (Language selected: Sign Supported English (SSE), Comment: interpreter comment).");
        }

        @Test
        void shouldKeepUnusedSignLanguageInterpreterInOtherDetailsWhenSpokenIsChosen() {
            IndividualDetails result = underTest.map(List.of(
                languageFlag("PF0015", "Language Interpreter", "kor", "Korean", null),
                languageFlag("RA0042", "Sign Language Interpreter", "sign-sse",
                    "Sign Supported English (SSE)", null)
            ));

            assertThat(result.getInterpreterLanguage()).isEqualTo("kor");
            assertThat(result.getOtherReasonableAdjustmentDetails()).isEqualTo(
                "Reasonable Adjustments: Sign Language Interpreter (Language selected: Sign Supported English (SSE)).");
        }

        @Test
        void shouldTruncateOtherDetailsLongerThanMaxLength() {
            String prefix = "Party Flags: Detained individual (Comment: ";
            String longComment = "x".repeat(IndividualDetailsFlagMapper.MAX_OTHER_DETAILS_LENGTH);

            IndividualDetails result = underTest.map(List.of(
                flag("PF0019", "Detained individual", "Active", longComment, false)
            ));

            String marker = IndividualDetailsFlagMapper.TRUNCATION_MARKER;
            String expected = (prefix + longComment + ").")
                .substring(0, IndividualDetailsFlagMapper.MAX_OTHER_DETAILS_LENGTH - marker.length()) + marker;
            assertThat(result.getOtherReasonableAdjustmentDetails())
                .hasSize(IndividualDetailsFlagMapper.MAX_OTHER_DETAILS_LENGTH)
                .endsWith(marker)
                .isEqualTo(expected);
        }

        @Test
        void shouldNotTruncateOtherDetailsAtMaxLength() {
            String prefix = "Party Flags: Detained individual (Comment: ";
            String suffix = ").";
            String comment = "x".repeat(
                IndividualDetailsFlagMapper.MAX_OTHER_DETAILS_LENGTH - prefix.length() - suffix.length());

            IndividualDetails result = underTest.map(List.of(
                flag("PF0019", "Detained individual", "Active", comment, false)
            ));

            assertThat(result.getOtherReasonableAdjustmentDetails())
                .hasSize(IndividualDetailsFlagMapper.MAX_OTHER_DETAILS_LENGTH)
                .isEqualTo(prefix + comment + suffix);
        }
    }

    private static CasePartyFlagEntity flag(String code, String name, String status, String comment,
                                            boolean hearingRelevant) {
        CasePartyFlagEntity flag = new CasePartyFlagEntity();
        flag.setFlagRefData(FlagRefDataEntity.builder()
            .flagCode(code)
            .flagName(name)
            .hearingRelevant(hearingRelevant)
            .build());
        flag.setDefaultStatus(status);
        flag.setFlagComment(comment);
        return flag;
    }

    private static CasePartyFlagEntity languageFlag(String code, String name, String languageKey, String language,
                                                    String comment) {
        CasePartyFlagEntity flag = flag(code, name, "Active", comment, true);
        flag.setSubTypeKey(languageKey);
        flag.setSubTypeValue(language);
        return flag;
    }
}

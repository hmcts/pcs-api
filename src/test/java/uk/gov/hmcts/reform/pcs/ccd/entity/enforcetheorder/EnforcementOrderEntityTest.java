package uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;

import static org.assertj.core.api.Assertions.assertThat;

class EnforcementOrderEntityTest {

    @Test
    void shouldReturnLanguageFromWarrantDetails() {
        EnforcementOrderEntity order = EnforcementOrderEntity.builder()
            .warrantDetails(WarrantEntity.builder().languageUsed(LanguageUsed.WELSH).build())
            .build();

        assertThat(order.languageUsed()).isEqualTo(LanguageUsed.WELSH);
    }

    @Test
    void shouldReturnLanguageFromWritDetails() {
        EnforcementOrderEntity order = EnforcementOrderEntity.builder()
            .writDetails(WritEntity.builder().languageUsed(LanguageUsed.ENGLISH_AND_WELSH).build())
            .build();

        assertThat(order.languageUsed()).isEqualTo(LanguageUsed.ENGLISH_AND_WELSH);
    }

    @Test
    void shouldReturnNullWhenNoDetailsAreSet() {
        assertThat(EnforcementOrderEntity.builder().build().languageUsed()).isNull();
    }
}

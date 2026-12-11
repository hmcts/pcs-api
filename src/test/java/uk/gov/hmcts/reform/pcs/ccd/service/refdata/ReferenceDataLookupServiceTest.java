package uk.gov.hmcts.reform.pcs.ccd.service.refdata;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.refdata.ReferenceDataCategory;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ReferenceDataLookupServiceTest {

    @Mock
    private EntityManager entityManager;
    @Mock
    private Query query;

    private ReferenceDataLookupService underTest;

    @BeforeEach
    void setUp() {
        underTest = new ReferenceDataLookupService();
        ReflectionTestUtils.setField(underTest, "entityManager", entityManager);
    }

    @Test
    void shouldReturnEnglishLabelWhenKeyPresent() {
        // Given
        stubQuery(List.of("Assured tenancy"));

        // When
        Optional<String> label = underTest.lookupLabel(
            ReferenceDataCategory.TENANCY_TYPE, "TODO-tenancyType-ASSURED_TENANCY", false);

        // Then
        assertThat(label).contains("Assured tenancy");
        verify(entityManager).createNativeQuery(contains("value_en"));
        verify(query).setParameter(eq("key"), eq("TODO-tenancyType-ASSURED_TENANCY"));
    }

    @Test
    void shouldReturnWelshLabelWhenWelshRequestedAndSupported() {
        // Given
        stubQuery(List.of("Tenantiaeth sicr"));

        // When
        Optional<String> label = underTest.lookupLabel(
            ReferenceDataCategory.TENANCY_TYPE, "TODO-tenancyType-ASSURED_TENANCY", true);

        // Then
        assertThat(label).contains("Tenantiaeth sicr");
        verify(entityManager).createNativeQuery(contains("value_cy"));
    }

    @Test
    void shouldReturnEmptyAndNotQueryWhenKeyIsNull() {
        // When
        Optional<String> label = underTest.lookupLabel(ReferenceDataCategory.TENANCY_TYPE, null, false);

        // Then
        assertThat(label).isEmpty();
        verifyNoInteractions(entityManager);
    }

    @Test
    void shouldReturnEmptyAndNotQueryWhenKeyIsBlank() {
        // When
        Optional<String> label = underTest.lookupLabel(ReferenceDataCategory.TENANCY_TYPE, "  ", false);

        // Then
        assertThat(label).isEmpty();
        verify(entityManager, never()).createNativeQuery(anyString());
    }

    @Test
    void shouldReturnEmptyWhenKeyUnknown() {
        // Given
        stubQuery(List.of());

        // When
        Optional<String> label = underTest.lookupLabel(
            ReferenceDataCategory.TENANCY_TYPE, "does-not-exist", false);

        // Then
        assertThat(label).isEmpty();
    }

    private void stubQuery(List<?> results) {
        when(entityManager.createNativeQuery(anyString())).thenReturn(query);
        when(query.setParameter(eq("key"), anyString())).thenReturn(query);
        when(query.getResultList()).thenReturn(results);
    }

}

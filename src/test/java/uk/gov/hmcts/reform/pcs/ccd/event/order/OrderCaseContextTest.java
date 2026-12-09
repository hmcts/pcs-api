package uk.gov.hmcts.reform.pcs.ccd.event.order;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.order.OrderStart;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.CaseBundleRepository;
import uk.gov.hmcts.reform.pcs.ccd.repository.SubmittedDraftOrderRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.CaseNameFormatter;
import uk.gov.hmcts.reform.pcs.ccd.service.party.PartyService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.ccd.view.CaseBundlesView;

import uk.gov.hmcts.reform.pcs.location.model.CourtVenue;
import uk.gov.hmcts.reform.pcs.location.service.LocationReferenceService;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderCaseContextTest {

    private static final long CASE_REFERENCE = 1234L;
    private static final int COURT = 20262;

    @Mock
    private AddressMapper addressMapper;
    @Mock
    private PartyService partyService;
    @Mock
    private CaseNameFormatter caseNameFormatter;
    @Mock
    private OrderTasks orderTasks;
    @Mock
    private CaseBundleRepository bundles;
    @Mock
    private CaseBundlesView bundleView;
    @Mock
    private LocationReferenceService locationReferenceService;
    @Mock
    private SubmittedDraftOrderRepository submittedDraftOrders;

    private OrderCaseContext underTest;

    @BeforeEach
    void setUp() {
        underTest = new OrderCaseContext(addressMapper, partyService, caseNameFormatter, orderTasks,
                                         bundles, bundleView, locationReferenceService, submittedDraftOrders);
    }

    @Test
    void shouldSetCaseNameForOrderStartCaseContext() {
        // Given
        String expectedCaseName = "some case name";
        when(caseNameFormatter.formatCaseName(anyList(), anyList())).thenReturn(expectedCaseName);
        when(locationReferenceService.getCourtVenues(List.of(COURT))).thenReturn(List.of(mock(CourtVenue.class)));

        ClaimEntity mainClaim = ClaimEntity.builder()
            .build();

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .caseManagementLocation(COURT)
            .claims(List.of(mainClaim))
            .build();

        // When
        OrderStart.CaseContext orderStartCaseContext = underTest.of(pcsCaseEntity);

        // Then
        assertThat(orderStartCaseContext.caseName()).isEqualTo(expectedCaseName);
    }

    @Test
    void shouldNameTheCourtByItsSiteName() {
        // Given
        CourtVenue venue = mock(CourtVenue.class);
        when(venue.siteName()).thenReturn("Huddersfield County Court and Family Court");
        when(venue.courtName()).thenReturn("Huddersfield County Court And Family Court");
        when(locationReferenceService.getCourtVenues(List.of(COURT))).thenReturn(List.of(venue));

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .caseManagementLocation(COURT)
            .claims(List.of(ClaimEntity.builder().build()))
            .build();

        // When
        OrderStart.CaseContext orderStartCaseContext = underTest.of(pcsCaseEntity);

        // Then
        assertThat(orderStartCaseContext.court()).isEqualTo("Huddersfield County Court and Family Court");
    }

    @Test
    void shouldNameTheCourtByItsCourtNameWithoutASiteName() {
        // Given
        CourtVenue venue = mock(CourtVenue.class);
        when(venue.courtName()).thenReturn("Bradford Combined Court Centre");
        when(locationReferenceService.getCourtVenues(List.of(COURT))).thenReturn(List.of(venue));

        PcsCaseEntity pcsCaseEntity = PcsCaseEntity.builder()
            .caseReference(CASE_REFERENCE)
            .caseManagementLocation(COURT)
            .claims(List.of(ClaimEntity.builder().build()))
            .build();

        // When
        OrderStart.CaseContext orderStartCaseContext = underTest.of(pcsCaseEntity);

        // Then
        assertThat(orderStartCaseContext.court()).isEqualTo("Bradford Combined Court Centre");
    }
}

package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import uk.gov.hmcts.reform.pcs.ccd.event.EventId;
import uk.gov.hmcts.reform.pcs.ccd.repository.DraftCaseDataRepository;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

@PcsCcdEventTest
class DraftCaseDataServiceFirstSaveIT extends AbstractPostgresContainerIT {

    private static final long CASE_REFERENCE = 1000000000000020L;
    private static final EventId EVENT = EventId.resumePossessionClaim;
    private static final String USER_ID = "00000000-0000-0000-0000-000000000020";
    private static final int FIRST_SAVES = 8;

    @Autowired
    private DraftCaseDataService underTest;

    @Autowired
    private DraftCaseDataRepository draftCaseDataRepository;

    @Autowired
    private SecurityContextService securityContextService;

    @Test
    void shouldCreateOneUserKeyedDraftWhenFirstSavesRace() {
        // Given a citizen, whose draft belongs to them alone and has no unique index to stop a second row
        doReturn(true).when(securityContextService).isCitizen();
        doReturn(UserInfo.builder().uid(USER_ID).build()).when(securityContextService).getCurrentUserDetails();
        CountDownLatch start = new CountDownLatch(1);

        // When
        List<CompletableFuture<Void>> saves = IntStream.range(0, FIRST_SAVES)
            .mapToObj(i -> CompletableFuture.runAsync(() -> {
                await(start);
                underTest.updateUnsubmittedCaseData(CASE_REFERENCE, EVENT, json -> json);
            }))
            .toList();
        start.countDown();
        saves.forEach(CompletableFuture::join);

        // Then
        assertThat(draftCaseDataRepository.findByCaseReferenceAndEventId(CASE_REFERENCE, EVENT)).hasSize(1);
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}

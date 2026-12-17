package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.util.HtmlUtils;
import uk.gov.hmcts.reform.pcs.ccd.domain.DocumentType;
import uk.gov.hmcts.reform.pcs.ccd.domain.FeatureFlags;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.claimactivitylog.PackDocumentRef;
import uk.gov.hmcts.reform.pcs.ccd.entity.DocumentEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.AccessCodeActivityLogService;
import uk.gov.hmcts.reform.pcs.ccd.service.accesscode.AccessCodeLetterLanguage;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.LetterType;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.MissingPostalAddressException;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.SentLetter;
import uk.gov.hmcts.reform.pcs.config.AbstractPostgresContainerIT;
import uk.gov.hmcts.reform.pcs.config.PcsCcdEventTest;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.notify.entities.CaseNotification;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationClaimType;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationStatus;
import uk.gov.hmcts.reform.pcs.notify.model.NotificationType;
import uk.gov.hmcts.reform.pcs.notify.repository.NotificationRepository;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doReturn;

@PcsCcdEventTest
class NotificationsViewIT extends AbstractPostgresContainerIT {

    @Autowired
    private NotificationsView notificationsView;
    @Autowired
    private AccessCodeActivityLogService accessCodeActivityLogService;
    @Autowired
    private PcsCaseRepository pcsCaseRepository;
    @Autowired
    private NotificationRepository notificationRepository;
    @Autowired
    private TransactionTemplate transactionTemplate;
    @Autowired
    private JdbcTemplate jdbcTemplate;
    @Autowired
    private SecurityContextService securityContextService;

    @BeforeEach
    void readAsCourtStaff() {
        readAs("caseworker-pcs", "hearing-centre-admin");
    }

    @Test
    void buildsNothingForSomeoneWhoIsNotCourtStaffOrAJudge() {
        PcsCaseEntity pcsCase = pcsCaseRepository.saveAndFlush(newCase());
        readAs("caseworker-pcs", "citizen");

        assertThat(render(pcsCase.getId())).isNull();
    }

    @Test
    void showsAJudgeTheNotificationsSent() {
        PcsCaseEntity pcsCase = pcsCaseRepository.saveAndFlush(newCase());
        notificationRepository.save(email(pcsCase));
        readAs("caseworker-pcs", "judge");

        assertThat(render(pcsCase.getId())).contains("possessions@example.com", "Your claim has been issued");
    }

    @Test
    void showsNoNotificationsOnACaseWithNone() {
        PcsCaseEntity pcsCase = pcsCaseRepository.saveAndFlush(newCase());

        assertThat(render(pcsCase.getId())).contains("No notifications recorded.").doesNotContain("<table");
    }

    @Test
    void showsLettersSentToBulkPrintAndEmailsNewestFirst() {
        PcsCaseEntity pcsCase = newCase();
        PartyEntity defendant = PartyEntity.builder().firstName("Billy").lastName("Wright").build();
        PartyEntity claimant = PartyEntity.builder().orgName("Possessions Ltd").build();
        pcsCase.addParty(defendant);
        pcsCase.addParty(claimant);
        DocumentEntity claimForm = DocumentEntity.builder().type(DocumentType.CLAIM).fileName("Claim form.pdf")
            .url("http://dm-store/documents/" + UUID.randomUUID()).build();
        DocumentEntity accessCode = DocumentEntity.builder().type(DocumentType.DEFENDANT_ACCESS_CODE)
            .language(AccessCodeLetterLanguage.WELSH).fileName("Defendant Access Code Welsh " + UUID.randomUUID())
            .url("http://dm-store/documents/" + UUID.randomUUID()).build();
        DocumentEntity rentStatement = DocumentEntity.builder().type(DocumentType.RENT_STATEMENT)
            .fileName("arrears march - Claimant 1.pdf").url("http://dm-store/documents/" + UUID.randomUUID())
            .build();
        pcsCase.addDocument(claimForm);
        pcsCase.addDocument(accessCode);
        pcsCase.addDocument(rentStatement);
        pcsCaseRepository.saveAndFlush(pcsCase);
        List<PackDocumentRef> pack = List.of(new PackDocumentRef(claimForm.getId(), DocumentType.CLAIM, null, false),
            new PackDocumentRef(accessCode.getId(), DocumentType.DEFENDANT_ACCESS_CODE, 2, true),
            new PackDocumentRef(rentStatement.getId(), DocumentType.RENT_STATEMENT, null, false));
        UUID letterId = UUID.randomUUID();

        accessCodeActivityLogService.recordPackFailed(pcsCase, defendant,
            PackDetails.failed(LetterType.DEFENDANT_CLAIM_PACK, pack, new IllegalStateException("boom")));
        accessCodeActivityLogService.recordPackSent(pcsCase, defendant,
            PackDetails.sent(LetterType.DEFENDANT_CLAIM_PACK, pack, letterId),
            new SentLetter(letterId, "Billy Wright", List.of("15 Garden Drive", "Luton", "LU1 1AB")));
        jdbcTemplate.update("UPDATE party SET first_name = 'William' WHERE id = ?", defendant.getId());
        jdbcTemplate.update("UPDATE letter SET status = 'POSTED', printed_at = '2026-11-27 10:00' "
            + "WHERE letter_id = ?", letterId);
        UUID unconfirmedId = UUID.randomUUID();
        accessCodeActivityLogService.recordPackSent(pcsCase, claimant,
            PackDetails.sent(LetterType.CLAIMANT_CLAIM_PACK, pack, unconfirmedId),
            new SentLetter(unconfirmedId, "Possessions Ltd", List.of("1 Tree Lane", "London")));
        jdbcTemplate.update("UPDATE letter SET status = 'NO_REPORT_ABORTED', sent_to_print_at = '2026-11-20 18:00' "
            + "WHERE letter_id = ?", unconfirmedId);
        accessCodeActivityLogService.recordPackFailed(pcsCase, claimant,
            PackDetails.failed(LetterType.DEFENCE_PACK, pack, new MissingPostalAddressException("none")));
        notificationRepository.save(email(pcsCase));

        String html = render(pcsCase.getId());

        assertThat(html.split("<td class=\"govuk-table__cell govuk-!-font-size-16\">Post</td>")).hasSize(3);
        assertThat(html)
            .contains("Claim pack (defendant)", "Billy Wright", "15 Garden Drive, Luton, LU1 1AB",
                      "Claim form<br>Access code letter (Welsh) – defendant 2<br>Rent statement · arrears march.pdf<",
                      "Posted", "Printed 27 Nov 2026 · Treated as received 3 Dec 2026")
            .contains("possessions@example.com", "Delivered", "Your claim has been issued",
                      "Dear Possessions Ltd,<br><br>Your claim")
            .contains("Claim pack (claimant)", "Print unconfirmed", "Sent to print 20 Nov 2026")
            .doesNotContain("William Wright", "Claim form.pdf", "Defendant Access Code", "Claimant 1")
            .doesNotContain("Defence pack", "\n");
        assertThat(html.indexOf("Claim pack (defendant)")).isLessThan(html.indexOf("possessions@example.com"));
    }

    private String render(UUID caseId) {
        return transactionTemplate.execute(status -> {
            PCSCase pcsCase = PCSCase.builder()
                .featureFlags(FeatureFlags.builder().hearingAndNotificationTabsEnabled(VerticalYesNo.YES).build())
                .build();
            notificationsView.setCaseFields(pcsCase, pcsCaseRepository.findById(caseId).orElseThrow());
            String markdown = pcsCase.getNotificationsMarkdown();
            return markdown == null ? null : HtmlUtils.htmlUnescape(markdown);
        });
    }

    private void readAs(String... roles) {
        doReturn(UserInfo.builder().uid(UUID.randomUUID().toString()).roles(List.of(roles)).build())
            .when(securityContextService).getCurrentUserDetails();
        doReturn(true).when(securityContextService).isSystemUser();
    }

    private static PcsCaseEntity newCase() {
        PcsCaseEntity pcsCase = new PcsCaseEntity();
        pcsCase.setCaseReference(ThreadLocalRandom.current().nextLong(1_000_000_000_000_000L, 9_999_999_999_999_999L));
        return pcsCase;
    }

    private static CaseNotification email(PcsCaseEntity pcsCase) {
        CaseNotification email = new CaseNotification();
        email.setPcsCase(pcsCase);
        email.setRecipient("possessions@example.com");
        email.setType(NotificationType.EMAIL);
        email.setStatus(NotificationStatus.DELIVERED);
        email.setClaimType(NotificationClaimType.POSSESSION_CLAIM);
        email.setSubject("Your claim has been issued");
        email.setBody("Dear Possessions Ltd,\n\nYour claim has been issued.");
        email.setSubmittedAt(Instant.parse("2026-11-25T16:45:00Z"));
        email.setLastUpdatedAt(Instant.parse("2026-11-25T16:50:00Z"));
        return email;
    }
}

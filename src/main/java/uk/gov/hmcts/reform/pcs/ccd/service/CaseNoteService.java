package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AllArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.CaseNoteEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.PcsCaseRepository;
import uk.gov.hmcts.reform.pcs.idam.UserInfo;
import uk.gov.hmcts.reform.pcs.security.SecurityContextService;

import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Service
@AllArgsConstructor
public class CaseNoteService {

    private static final int CREATED_BY_LENGTH = 50;
    private static final String DEFAULT_AUTHOR = "Caseworker";

    private final PcsCaseService pcsCaseService;
    private PcsCaseRepository pcsCaseRepository;
    private final SecurityContextService securityContextService;
    private final Clock utcClock;

    public void addCaseNote(long caseReference, PCSCase pcsCase) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        CaseNoteEntity caseNoteEntity = createCaseNoteEntity(pcsCase);
        pcsCaseEntity.addCaseNote(caseNoteEntity);
        pcsCaseRepository.save(pcsCaseEntity);
    }

    /**
     * Adds notes to a case that is being created, in the transaction that creates it.
     */
    public void addCaseNotes(PcsCaseEntity pcsCaseEntity, List<String> notes) {
        String author = Optional.ofNullable(securityContextService.getCurrentUserDetails())
            .map(UserInfo::getName)
            .filter(StringUtils::isNotBlank)
            .map(name -> StringUtils.left(name, CREATED_BY_LENGTH))
            .orElse(DEFAULT_AUTHOR);
        notes.forEach(note -> pcsCaseEntity.addCaseNote(CaseNoteEntity.builder()
            .createdBy(author)
            .note(note)
            .createdOn(Instant.now(utcClock))
            .build()));
    }

    private CaseNoteEntity createCaseNoteEntity(PCSCase pcsCase) {
        UserInfo userInfo = securityContextService.getCurrentUserDetails();

        return CaseNoteEntity
            .builder()
            .createdBy(userInfo.getName())
            .note(pcsCase.getNote())
            .createdOn(Instant.now(utcClock))
            .build();
    }
}

package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import uk.gov.hmcts.reform.pcs.ccd.domain.bailiff.AddBailiffNoteRequest;
import uk.gov.hmcts.reform.pcs.ccd.enforcementorder.EnforcementOrderMediator;
import uk.gov.hmcts.reform.pcs.ccd.entity.BailiffNoteEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.UserNameEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.exception.EnforcementApplicationNotFoundException;

@Service
@AllArgsConstructor
public class BailiffNoteService {

    private final PcsCaseService pcsCaseService;
    private final EnforcementOrderMediator enforcementOrderMediator;
    private final UserNameService userNameService;

    public void addBailiffNote(long caseReference, AddBailiffNoteRequest addBailiffNoteRequest) {
        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        EnforcementApplicationEntity enforcementApplication = enforcementOrderMediator
            .getEnforcementOrder(pcsCaseEntity)
            .orElseThrow(
                () -> new EnforcementApplicationNotFoundException("No enforcement found for case " + caseReference)
            );

        BailiffNoteEntity bailiffNote = createBailiffNoteEntity(addBailiffNoteRequest.getNoteContent());
        enforcementApplication.addBailiffNote(bailiffNote);
    }

    private BailiffNoteEntity createBailiffNoteEntity(String noteContent) {

        UserNameEntity userNameEntity = userNameService.getOrCreateUserNameEntity();

        return BailiffNoteEntity.builder()
            .note(noteContent)
            .user(userNameEntity)
            .build();
    }
}

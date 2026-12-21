package uk.gov.hmcts.reform.pcs.ccd.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementApplicationEntity;
import uk.gov.hmcts.reform.pcs.ccd.repository.StatementOfTruthRepository;
import uk.gov.hmcts.reform.pcs.ccd.service.enforcetheorder.mapper.StatementOfTruthMapper;

import java.time.Clock;
import java.time.LocalDateTime;

@Service
@RequiredArgsConstructor
public class StatementOfTruthService {

    private final StatementOfTruthMapper statementOfTruthMapper;
    private final StatementOfTruthRepository statementOfTruthRepository;
    private final Clock utcClock;

    @Transactional
    public void processStatementOfTruth(StatementOfTruthDetails statementOfTruthDetails,
                                        EnforcementApplicationEntity enforcementOrderEntity) {
        StatementOfTruthEntity statementOfTruthEntity =
                statementOfTruthMapper.toEntity(statementOfTruthDetails);
        enforcementOrderEntity.setStatementOfTruth(statementOfTruthRepository.save(statementOfTruthEntity));
    }

    public StatementOfTruthEntity createStatementOfTruthEntity(PCSCase pcsCase) {
        if (pcsCase.getStatementOfTruth() == null
            || pcsCase.getStatementOfTruth().getCompletedBy() == null) {
            return null;
        }

        StatementOfTruthDetails statementOfTruth = pcsCase.getStatementOfTruth();
        StatementOfTruthCompletedBy completedBy = statementOfTruth.getCompletedBy();
        StatementOfTruthEntity.StatementOfTruthEntityBuilder sotBuilder = StatementOfTruthEntity.builder();
        sotBuilder.completedBy(completedBy);
        sotBuilder.completedDate(LocalDateTime.now(utcClock));

        if (completedBy == StatementOfTruthCompletedBy.CLAIMANT) {
            if (claimantAgreed(statementOfTruth)) {
                sotBuilder.accepted(YesOrNo.YES);
            }
            sotBuilder.fullName(statementOfTruth.getFullNameParty());
            sotBuilder.positionHeld(statementOfTruth.getPositionParty());
        } else if (completedBy == StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE) {
            if (legalRepAgreed(statementOfTruth)) {
                sotBuilder.accepted(YesOrNo.YES);
            }
            sotBuilder.fullName(statementOfTruth.getFullNameLegalRep());
            sotBuilder.firmName(statementOfTruth.getFirmNameLegalRep());
            sotBuilder.positionHeld(statementOfTruth.getPositionLegalRep());
        }
        return sotBuilder.build();
    }

    private static boolean claimantAgreed(StatementOfTruthDetails statementOfTruth) {
        return statementOfTruth.getAgreementClaimant().stream()
            .findFirst()
            .map(StatementOfTruthAgreementClaimant.BELIEVE_TRUE::equals)
            .orElse(false);
    }

    private static boolean legalRepAgreed(StatementOfTruthDetails statementOfTruth) {
        return statementOfTruth.getAgreementClaimantLegalRep().stream()
            .findFirst()
            .map(AgreementClaimantLegalRep.AGREED::equals)
            .orElse(false);
    }
}

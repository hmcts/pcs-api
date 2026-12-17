package uk.gov.hmcts.reform.pcs.paperscan.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import uk.gov.hmcts.ccd.sdk.type.AddressUK;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.PcsCaseService;
import uk.gov.hmcts.reform.pcs.ccd.util.AddressMapper;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ExtractedField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.FieldOutcome;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanField;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanValueParser;
import uk.gov.hmcts.reform.pcs.paperscan.repository.PaperScanRepository;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.util.List;

/**
 * Gives a case its property address, country, region and court as soon as the scan has been read, so that caseworkers
 * who can only see cases for their region or court can find it to review. It does nothing unless the property address
 * was read with confidence and its postcode works out to England or Wales.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ScanPropertyLocationService {

    private final PcsCaseService pcsCaseService;
    private final EligibilityService eligibilityService;
    private final AddressMapper addressMapper;
    private final PaperScanRepository paperScanRepository;

    @Transactional
    public boolean locate(long caseReference, List<ExtractedField> fields) {
        PCSCase probe = PCSCase.builder().build();
        boolean read = fields.stream()
            .filter(field -> field.field() == ScanField.PROPERTY_ADDRESS && field.outcome() == FieldOutcome.EXTRACTED)
            .anyMatch(field -> field.field().applyTo(probe, field.text()));
        AddressUK address = probe.getPropertyAddress();
        if (!read || address.getPostCode() == null
            || !ScanValueParser.POSTCODE.matcher(address.getPostCode()).matches()) {
            return false;
        }

        boolean reviewed = paperScanRepository.findWithLockByPcsCaseCaseReference(caseReference)
            .map(scan -> scan.getStatus() == PaperScanStatus.REVIEWED)
            .orElse(false);
        if (reviewed) {
            return false;
        }

        EligibilityResult eligibility = eligibilityService.checkEligibility(address.getPostCode(), null);
        LegislativeCountry country = eligibility.getLegislativeCountry();
        if (country != LegislativeCountry.ENGLAND && country != LegislativeCountry.WALES) {
            return false;
        }
        probe.setLegislativeCountry(eligibility.getLegislativeCountry());
        pcsCaseService.allocateRegionId(probe);

        PcsCaseEntity pcsCaseEntity = pcsCaseService.loadCase(caseReference);
        pcsCaseEntity.setPropertyAddress(addressMapper.toAddressEntityAndNormalise(address));
        pcsCaseEntity.setLegislativeCountry(probe.getLegislativeCountry());
        pcsCaseEntity.setRegionId(probe.getRegionId());
        pcsCaseEntity.setBaseLocation(probe.getCaseManagementLocationNumber());
        pcsCaseEntity.setCaseManagementLocation(probe.getCaseManagementLocationNumber());
        return true;
    }
}

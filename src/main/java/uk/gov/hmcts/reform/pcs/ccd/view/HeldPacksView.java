package uk.gov.hmcts.reform.pcs.ccd.view;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.bulkprint.HeldPackFinder;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.util.ArrayList;

/**
 * Sets whether bulk print is holding back any pack on the case, which shows the Release Pack event.
 * Only looked up while the event's flag is on, so other case loads do no extra work.
 * This runs on every case load for every user, and the hold rules were written for the bulk print sweep, where a
 * bad case fails alone. So a failure here hides the event and is logged, rather than stopping the case loading.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class HeldPacksView {

    private final FeatureToggleService featureToggleService;
    private final HeldPackFinder heldPackFinder;

    public void setCaseFields(PCSCase pcsCase, PcsCaseEntity pcsCaseEntity) {
        if (!featureToggleService.isEnabled(FeatureFlag.RELEASE_PACK)) {
            pcsCase.setHasHeldPacks(YesOrNo.NO);
            return;
        }
        // Court staff may update the recipients but not create them, which keeps Add new and Remove off the
        // Release Pack event. CCD counts a field missing from the case as created, so the case always carries it.
        pcsCase.setReleasePackRecipients(new ArrayList<>());
        pcsCase.setHasHeldPacks(YesOrNo.from(hasHeldPacks(pcsCaseEntity)));
    }

    private boolean hasHeldPacks(PcsCaseEntity pcsCaseEntity) {
        try {
            return !heldPackFinder.findHeldPacks(pcsCaseEntity).isEmpty();
        } catch (RuntimeException e) {
            log.warn("Could not work out the held packs for case {}, so treating it as having none",
                     pcsCaseEntity.getId(), e);
            return false;
        }
    }
}

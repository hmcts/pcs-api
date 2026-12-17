package uk.gov.hmcts.reform.pcs.ccd.service.claimvalidation;

import org.springframework.util.CollectionUtils;

import java.util.Collection;
import java.util.List;

/**
 * A document the claimant says they can upload has to be uploaded.
 */
public final class DocumentRules {

    private DocumentRules() {
    }

    public static List<FieldProblem> requiredWhen(boolean canUpload, String field, Collection<?> documents) {
        return canUpload && CollectionUtils.isEmpty(documents) ? List.of(FieldProblem.required(field)) : List.of();
    }
}

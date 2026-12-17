package uk.gov.hmcts.reform.pcs.ccd.page.enforcetheorder;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Component;
import uk.gov.hmcts.ccd.sdk.api.TypedPropertyGetter;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.common.CcdPageConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.common.PageBuilder;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.common.PaymentsStatementDocument;
import uk.gov.hmcts.reform.pcs.ccd.page.CcdPage;

import java.util.List;

@Component
@AllArgsConstructor
public abstract class UploadPaymentsStatementPage implements CcdPageConfiguration, CcdPage {

    private static final String DOCUMENT_DETAILS_CONTENT  = """
        <p class="govuk-body">
            As the order is suspended, you must upload a statement of payments due and made under the judgment or order.
        </p>

        <p class="govuk-body govuk-!-font-weight-bold govuk-!-margin-0">
            Before you upload your documents
        </p>

        <p class="govuk-body">
            Give your document a name that explains what it is.
        </p>

        """;

    @Override
    public void addTo(PageBuilder pageBuilder) {
        String pageKey = getPageKey();
        pageBuilder
            .page(pageKey)
            .pageLabel("Upload statement of payments due and made under the judgment or order")
            .showCondition(getShowCondition())
            .label(pageKey + "-line-separator", "---")
            .label(pageKey + "-content", DOCUMENT_DETAILS_CONTENT)
            .complex(PCSCase::getEnforcementOrder)
            .mandatory(getUploadedDocumentsFieldName())
            .done()
            .build();
    }

    @Override
    public String getPageKey() {
        return CcdPage.derivePageKey(this.getClass());
    }

    public abstract String getShowCondition();

    public abstract TypedPropertyGetter<EnforcementOrder, List<ListValue<PaymentsStatementDocument>>>
        getUploadedDocumentsFieldName();
}

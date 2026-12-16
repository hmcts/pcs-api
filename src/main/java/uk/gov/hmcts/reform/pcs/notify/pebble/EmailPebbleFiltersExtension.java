package uk.gov.hmcts.reform.pcs.notify.pebble;

import io.pebbletemplates.pebble.extension.AbstractExtension;
import io.pebbletemplates.pebble.extension.Filter;
import uk.gov.hmcts.reform.pcs.ccd.pebble.InsetMarkdownFilter;

import java.util.HashMap;
import java.util.Map;

public class EmailPebbleFiltersExtension extends AbstractExtension {

    @Override
    public Map<String, Filter> getFilters() {
        Map<String, Filter> filters = new HashMap<>();
        filters.put("inset", new InsetMarkdownFilter());
        return filters;
    }

}


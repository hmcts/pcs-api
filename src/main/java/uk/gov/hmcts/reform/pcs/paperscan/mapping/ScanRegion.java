package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import java.util.List;

/**
 * Where a value was read on a page: the polygon's x and y pairs, each as a fraction of the page's width or height.
 */
public record ScanRegion(int page, List<Double> polygon) {
}

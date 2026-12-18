package uk.gov.hmcts.reform.pcs.paperscan.client.model;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * The parts of a Document Intelligence analyse operation that PCS reads. Everything else is ignored.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record AnalyzeOperation(String status, ErrorDetail error, AnalyzeResult analyzeResult) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record ErrorDetail(String code, String message, String type) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record AnalyzeResult(String modelId, List<KeyValuePair> keyValuePairs, List<Page> pages,
                               List<Paragraph> paragraphs) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KeyValuePair(Element key, Element value, Double confidence) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Element(String content, List<BoundingRegion> boundingRegions) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Paragraph(String role, String content, List<BoundingRegion> boundingRegions) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BoundingRegion(Integer pageNumber, List<Double> polygon) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Page(Integer pageNumber, Double width, Double height, String unit,
                       List<SelectionMark> selectionMarks) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SelectionMark(String state, Double confidence) {
    }
}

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
                               List<Paragraph> paragraphs, List<Table> tables) {

        public AnalyzeResult(String modelId, List<KeyValuePair> keyValuePairs, List<Page> pages,
                             List<Paragraph> paragraphs) {
            this(modelId, keyValuePairs, pages, paragraphs, null);
        }
    }

    /**
     * A table Document Intelligence found, as its cells with where each sits in the grid.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Table(Integer rowCount, Integer columnCount, List<Cell> cells, List<BoundingRegion> boundingRegions) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Cell(String kind, Integer rowIndex, Integer columnIndex, String content,
                       List<BoundingRegion> boundingRegions, List<Span> spans) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record KeyValuePair(Element key, Element value, Double confidence) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Element(String content, List<BoundingRegion> boundingRegions, List<Span> spans) {

        public Element(String content, List<BoundingRegion> boundingRegions) {
            this(content, boundingRegions, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Span(Integer offset, Integer length) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Paragraph(String role, String content, List<BoundingRegion> boundingRegions, List<Span> spans) {

        public Paragraph(String role, String content, List<BoundingRegion> boundingRegions) {
            this(role, content, boundingRegions, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record BoundingRegion(Integer pageNumber, List<Double> polygon) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Page(Integer pageNumber, Double width, Double height, String unit,
                       List<SelectionMark> selectionMarks, List<Word> words, List<Line> lines) {

        public Page(Integer pageNumber, Double width, Double height, String unit,
                    List<SelectionMark> selectionMarks, List<Word> words) {
            this(pageNumber, width, height, unit, selectionMarks, words, null);
        }

        public Page(Integer pageNumber, Double width, Double height, String unit,
                    List<SelectionMark> selectionMarks) {
            this(pageNumber, width, height, unit, selectionMarks, null, null);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Word(String content, Double confidence, Span span, List<Double> polygon) {

        public Word(String content, Double confidence, Span span) {
            this(content, confidence, span, null);
        }
    }

    /**
     * A line of text on a page, with where it sits in the text of the scan.
     */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Line(String content, List<Double> polygon, List<Span> spans) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SelectionMark(String state, Double confidence, List<Double> polygon, Span span) {

        public SelectionMark(String state, Double confidence) {
            this(state, confidence, null, null);
        }
    }
}

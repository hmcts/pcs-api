package uk.gov.hmcts.reform.pcs.paperscan.mapping;

import org.apache.commons.lang3.StringUtils;

import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The numbered questions and lettered items the N5 and the N119 print, each with the words it opens with. A numbered
 * paragraph is a question of the form only when it has one of these numbers and opens with the words the form
 * prints for it, so that a paragraph the claimant numbered in what they wrote ("1. The tenant ...", "12.50 was
 * paid") is part of the answer and not the start of the next question.
 */
final class PrintedQuestions {

    private static final Pattern NUMBER = Pattern.compile(
        "^\\s*(\\d{1,2}\\.\\d{1,2}|\\d{1,2}[a-z]?\\s*\\.|\\([a-z]\\))\\s*(?:\\([a-z]\\)\\s+)?[·•]?\\s*");
    private static final int STRAY_MARK_LENGTH = 3;
    private static final Pattern SELECTION_MARKS = Pattern.compile(":(?:un)?selected:");

    private static final Map<String, List<String>> OPENINGS = Map.ofEntries(
        Map.entry("1", List.of("please give the name", "the claimant has a right", "the claimant has have a right")),
        Map.entry("2", List.of("please give the name", "to the best of the")),
        Map.entry("3", List.of("grounds for possession", "about the tenancy", "the premises are let")),
        Map.entry("3.1", List.of("the claim for possession is made", "what type of tenancy")),
        Map.entry("3.2", List.of("is the claimant alleging", "the claimant is alleging", "the current rent is")),
        Map.entry("3.3", List.of("is the claimant claiming demotion", "is the claimant making a claim",
                                 "any unpaid rent or charge")),
        Map.entry("3.4", List.of("is the claimant claiming an order suspending", "does or will the claim include")),
        Map.entry("3.5", List.of("does or will the claim include")),
        Map.entry("4", List.of("reason for taking possession", "the reason the claimant")),
        Map.entry("4.1", List.of("the reason the claimant")),
        Map.entry("5", List.of("the following steps have already")),
        Map.entry("6", List.of("the appropriate")),
        Map.entry("7", List.of("about the defendant", "in the case of an application to terminate")),
        Map.entry("7.1", List.of("the following information is known")),
        Map.entry("8", List.of("about the claimant", "the following information is known")),
        Map.entry("8.1", List.of("the claimant is asking the court")),
        Map.entry("9", List.of("forfeiture")),
        Map.entry("9.1", List.of("there is no underlessee")),
        Map.entry("9a", List.of("the claimant is are asking")),
        Map.entry("9b", List.of("was the landlord registered")),
        Map.entry("9c", List.of("was the landlord licenced")),
        Map.entry("9d", List.of("has the landlord appointed")),
        Map.entry("10", List.of("what the court is being asked", "there is no underlessee")),
        Map.entry("10.1", List.of("the claimant asks the court")),
        Map.entry("10.2", List.of("in the alternative to possession")),
        Map.entry("11", List.of("the demotion claim", "the claimant asks the court")),
        Map.entry("12", List.of("the claimant is a", "in the alternative to possession")),
        Map.entry("13", List.of("has the claimant served", "the claim for a prohibited conduct")),
        Map.entry("14", List.of("the claimant is claiming", "the claimant is a community landlord")),
        Map.entry("15", List.of("have the claimant and the contract holder")),
        Map.entry("16", List.of("the claimant is making a claim for an order imposing")),
        Map.entry("(a)", List.of("because the defendant", "give the claimant possession")),
        Map.entry("(b)", List.of("the amount due under", "the current rent is", "pay the unpaid rent")),
        Map.entry("(c)", List.of("details", "any unpaid rent", "pay rent and any charge")),
        Map.entry("(d)", List.of("because the defendant", "pay the claimants costs")),
        Map.entry("(e)", List.of("because")),
        Map.entry("(f)", List.of("that in the case of non mandatory")));

    private PrintedQuestions() {
    }

    /**
     * Whether the paragraph starts with the number of a question or item of the form and the words the form prints
     * for it.
     */
    static boolean isPrinted(String paragraph) {
        if (paragraph == null) {
            return false;
        }
        String unmarked = SELECTION_MARKS.matcher(paragraph).replaceAll(" ");
        Matcher number = NUMBER.matcher(unmarked);
        if (!number.find()) {
            return false;
        }
        String id = StringUtils.stripEnd(number.group(1).replaceAll("\\s+", ""), ".");
        String rest = ScanFieldMapper.normalise(unmarked.substring(number.end()));
        return OPENINGS.getOrDefault(id, List.of()).stream().anyMatch(opening -> withinStart(rest, opening));
    }

    /**
     * Whether the paragraph opens with the words, allowing for a stray mark Document Intelligence read before them.
     */
    private static boolean withinStart(String text, String opening) {
        int at = text.indexOf(opening);
        return at >= 0 && at <= STRAY_MARK_LENGTH;
    }
}

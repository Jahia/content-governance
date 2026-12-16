package org.jahia.community.contentgovernance.inspectors;

import com.ibm.icu.text.BreakIterator;
import com.ibm.icu.util.ULocale;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.DoubleBinaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class Text {

    static final int MIN_SCORED_WORDS = 30;

    // Flesch Reading Ease and its adaptations, from the average sentence length and syllables per word.
    private static final Map<String, DoubleBinaryOperator> FORMULAS = Map.of(
            "en", (asl, asw) -> 206.835 - 1.015 * asl - 84.6 * asw,
            "fr", (asl, asw) -> 207 - 1.015 * asl - 73.6 * asw,
            "de", (asl, asw) -> 180 - asl - 58.5 * asw,
            "es", (asl, asw) -> 206.84 - 1.02 * asl - 60 * asw,
            "it", (asl, asw) -> 206 - asl - 65 * asw,
            "nl", (asl, asw) -> 206.835 - 0.93 * asl - 77 * asw,
            "pt", (asl, asw) -> 248.835 - 1.015 * asl - 84.6 * asw);
    private static final Map<String, Pattern> VOWELS = Map.of(
            "en", Pattern.compile("[aeiouy]+"),
            "fr", Pattern.compile("[aeiouyàâäéèêëîïôöùûüœæ]+"),
            "de", Pattern.compile("[aeiouyäöü]+"),
            "es", Pattern.compile("[aeiouáéíóúü]+"),
            "it", Pattern.compile("[aeiouàèéìíòóù]+"),
            "nl", Pattern.compile("[aeiouyáéèëíïóöú]+"),
            "pt", Pattern.compile("[aeiouáàâãéêíóôõú]+"));
    private static final Pattern HIATUS = Pattern.compile("[aeiouy][ëïü]");
    private static final Pattern NOT_LETTER = Pattern.compile("[^\\p{L}]");
    private static final Pattern SPACES = Pattern.compile("\\s+");

    private Text() {}

    static List<String> words(String text, String language) {
        BreakIterator boundaries = BreakIterator.getWordInstance(new ULocale(language));
        boundaries.setText(text);
        List<String> words = new ArrayList<>();
        for (int start = boundaries.first(), end = boundaries.next();
                end != BreakIterator.DONE;
                start = end, end = boundaries.next()) {
            if (boundaries.getRuleStatus() >= BreakIterator.WORD_NONE_LIMIT) {
                words.add(text.substring(start, end));
            }
        }
        return words;
    }

    static int wordCount(String sentence, String language) {
        return words(sentence, language).size();
    }

    /** "One two … nine ten.": the first and the last words of a sentence of more than {@code maxWords} words. */
    static String byItsEnds(String sentence, int maxWords, int ends) {
        if (wordCount(sentence, "") <= maxWords) {
            return sentence;
        }
        List<String> tokens = Arrays.asList(SPACES.split(sentence.strip()));
        return String.join(" ", tokens.subList(0, ends))
                + " … "
                + String.join(" ", tokens.subList(tokens.size() - ends, tokens.size()));
    }

    static List<String> sentences(String text, String language) {
        // The ss=standard keyword keeps an abbreviation such as "e.g." from ending a sentence.
        BreakIterator boundaries = BreakIterator.getSentenceInstance(new ULocale(language + "@ss=standard"));
        boundaries.setText(text);
        List<String> sentences = new ArrayList<>();
        for (int start = boundaries.first(), end = boundaries.next();
                end != BreakIterator.DONE;
                start = end, end = boundaries.next()) {
            String sentence = text.substring(start, end).strip();
            if (wordCount(sentence, language) > 1) {
                sentences.add(sentence);
            }
        }
        return sentences;
    }

    static Integer readingEase(String text, String language) {
        DoubleBinaryOperator formula = FORMULAS.get(language);
        List<String> words = words(text, language);
        if (formula == null || words.size() < MIN_SCORED_WORDS) {
            return null;
        }
        int sentences = Math.max(1, sentences(text, language).size());
        double asl = (double) words.size() / sentences;
        double asw = words.stream().mapToInt(word -> syllables(word, language)).sum() / (double) words.size();
        return (int) Math.round(Math.min(100, Math.max(0, formula.applyAsDouble(asl, asw))));
    }

    static int syllables(String word, String language) {
        String letters = NOT_LETTER.matcher(word.toLowerCase(Locale.ROOT)).replaceAll("");
        if (letters.isEmpty()) {
            return 0;
        }
        int count = count(VOWELS.getOrDefault(language, VOWELS.get("en")).matcher(letters));
        if ("fr".equals(language) || "nl".equals(language)) {
            count += count(HIATUS.matcher(letters));
        }
        boolean silentEnd =
                letters.endsWith("e") || letters.endsWith("es") || "en".equals(language) && letters.endsWith("ed");
        if (count > 1 && ("en".equals(language) || "fr".equals(language)) && silentEnd) {
            count--;
        }
        return Math.max(1, count);
    }

    private static int count(Matcher matcher) {
        int count = 0;
        while (matcher.find()) {
            count++;
        }
        return count;
    }
}

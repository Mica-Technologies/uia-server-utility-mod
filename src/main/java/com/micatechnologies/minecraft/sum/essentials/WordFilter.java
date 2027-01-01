package com.micatechnologies.minecraft.sum.essentials;

import com.micatechnologies.minecraft.sum.Sum;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/** Covers up unwanted words. */
final class WordFilter {

    private final List<Pattern> patterns = new ArrayList<>();
    private final String symbol;

    /** A word is a regular expression matched whole, or anywhere when it starts with {@code !}. */
    WordFilter(String[] words, String symbol) {
        this.symbol = symbol.isEmpty() ? "#" : symbol.substring(0, 1);
        for (String raw : words) {
            String word = raw.trim();
            boolean anywhere = word.startsWith("!");
            if (anywhere) word = word.substring(1);
            if (word.isEmpty()) continue;
            try {
                patterns.add(Pattern.compile(anywhere ? word : "\\b(?:" + word + ")\\b",
                    Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE));
            } catch (PatternSyntaxException e) {
                Sum.LOGGER.warn("[chat] chat.filteredWords: \"{}\" is not a valid expression and is left out", raw);
            }
        }
    }

    /** As {@link #clean}, and also finds words split up by color codes. Those lose their colors. */
    String cleanColored(String text) {
        String cleaned = clean(text);
        String plain = ChatText.strip(cleaned);
        String cleanedPlain = clean(plain);
        return cleanedPlain.equals(plain) ? cleaned : cleanedPlain;
    }

    /** The same text with those words covered. Returns {@code text} itself when there are none. */
    String clean(String text) {
        String cleaned = text;
        for (Pattern pattern : patterns) {
            Matcher m = pattern.matcher(cleaned);
            StringBuffer out = new StringBuffer();
            boolean found = false;
            while (m.find()) {
                // An expression such as "x*" also matches nothing at all.
                if (m.end() == m.start()) continue;
                found = true;
                StringBuilder cover = new StringBuilder();
                for (int i = m.start(); i < m.end(); i++) cover.append(symbol);
                m.appendReplacement(out, Matcher.quoteReplacement(cover.toString()));
            }
            if (found) cleaned = m.appendTail(out).toString();
        }
        return cleaned;
    }
}

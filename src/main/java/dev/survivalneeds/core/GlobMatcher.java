package dev.survivalneeds.core;

import java.util.regex.Pattern;

public final class GlobMatcher {
    private final Pattern regex;
    private final int specificity;

    public GlobMatcher(String glob) {
        StringBuilder sb = new StringBuilder();
        int literal = 0;
        for (char c : glob.toCharArray()) {
            if (c == '*') sb.append(".*");
            else if (c == '?') sb.append('.');
            else { sb.append(Pattern.quote(String.valueOf(c))); literal++; }
        }
        this.regex = Pattern.compile(sb.toString(), Pattern.CASE_INSENSITIVE);
        this.specificity = literal;
    }

    public boolean matches(String s) { return regex.matcher(s).matches(); }
    /** Nombre de caractères littéraux : plus c'est grand, plus le motif est précis. */
    public int specificity() { return specificity; }
}

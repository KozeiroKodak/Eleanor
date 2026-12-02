package io.github.kozeirokodak.eleanor;
import java.util.regex.Pattern;
final class TranscriptContext{
    private static final Pattern NAME=Pattern.compile("^(?:e\\s+leon[oa]r|eleanor|eleonor)(?=\\s|[,!?]|$)",Pattern.CASE_INSENSITIVE|Pattern.UNICODE_CASE);
    // Conservative name-only correction. Do not change numbers, arbitrary words or speaker intent.
    static String suggest(String raw){return NAME.matcher(raw).replaceFirst("Eleonor");}
}

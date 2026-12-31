package th.tq.car;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class WakePhrase {
    private static final Pattern PREFIX=Pattern.compile(
        "^\\s*(?:เฮ้(?:ย)?|เฮ|hey|เรียก)\\s*(?:เจมิ(?:นี่|นี|นิ|นาย|ไนท์|ไน)|gemini(?![a-z]))[ ,.!?]*",
        Pattern.CASE_INSENSITIVE);

    // null means unrelated audio. An empty command opens one follow-up listening turn.
    static String command(String transcript) {
        Matcher match=PREFIX.matcher(transcript);
        return match.find()?transcript.substring(match.end()).trim():null;
    }
}

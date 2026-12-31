package th.tq.car;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class WakePhrase {
    private static final String GAP="[\\s,.:!?…\\-\\u200B]*";
    private static final String NAME="(?:เจ(?:็?ม)?\\s*ม[ิี]\\s*(?:นี่|นี|นิ|นาย|ไนท์|ไน|นัย)|gemini(?![a-z]))";
    private static final Pattern PREFIX=Pattern.compile(
        "^"+GAP+"(?:เฮ้ย?|เฮ|เฮย์|เฮ่|hey|เรียก|โอเค|ok(?:ay)?)"+GAP+NAME+GAP,
        Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME_ONLY=Pattern.compile("^"+GAP+NAME+GAP+"$",Pattern.CASE_INSENSITIVE);

    // null means unrelated audio. An empty command opens one follow-up listening turn.
    static String command(String transcript) {
        if(transcript==null) return null;
        Matcher match=PREFIX.matcher(transcript);
        if(match.find()) return transcript.substring(match.end()).trim();
        return NAME_ONLY.matcher(transcript).matches()?"":null;
    }

    static String result(List<String> alternatives,boolean commandMode) {
        if(alternatives==null || alternatives.isEmpty()) return null;
        String first=alternatives.get(0);
        String tail=command(first);
        if(tail!=null) return tail;
        if(commandMode) return first==null || first.trim().isEmpty()?null:first.trim();
        // A less likely transcription may wake the assistant, but must not execute a guessed command.
        for(int i=1;i<alternatives.size();i++) if(command(alternatives.get(i))!=null) return "";
        return null;
    }
}

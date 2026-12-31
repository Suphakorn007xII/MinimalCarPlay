package th.tq.car;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class WakePhrase {
    private static final String GAP="[\\s,.:!?…\\-\\u200B]*";
    private static final String NAME="(?:ปา\\s*เจ\\s*โร่?|pajero)(?![a-z0-9])";
    private static final Pattern PREFIX=Pattern.compile(
        "^"+GAP+"(?:เฮ้ย?|เฮ|เฮย์|เฮ่|hey|เรียก|โอเค|ok(?:ay)?)"+GAP+NAME+GAP,
        Pattern.CASE_INSENSITIVE);
    private static final Pattern NAME_ONLY=Pattern.compile("^"+GAP+NAME+GAP+"$",Pattern.CASE_INSENSITIVE);

    // Recognize a prefix, but never execute text captured during wake listening.
    static String command(String transcript) {
        if(transcript==null) return null;
        Matcher match=PREFIX.matcher(transcript);
        if(match.find()) return transcript.substring(match.end()).trim();
        return NAME_ONLY.matcher(transcript).matches()?"":null;
    }

    enum Step { WAIT, TRIGGER, ACCEPT, DROP }

    static final class Turn {
        private boolean command,ready,finished;

        void begin(boolean commandMode) {
            command=commandMode;ready=false;finished=false;
        }

        boolean ready() {
            if(ready || finished) return false;
            ready=true;
            return true;
        }

        Step result(List<String> alternatives,boolean partial) {
            if(finished) return Step.DROP;
            String text=alternatives==null || alternatives.isEmpty()?null:alternatives.get(0);
            if(!command && WakePhrase.command(text)!=null) {
                finished=true;
                return Step.TRIGGER;
            }
            if(partial) return Step.WAIT;
            finished=true;
            if(!command || !ready || text==null || text.trim().isEmpty() || WakePhrase.command(text)!=null)
                return Step.DROP;
            return Step.ACCEPT;
        }
    }
}

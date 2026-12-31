package th.tq.car;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class KeyFile {
    static String parse(String text) {
        String value=text.replace("\ufeff","").trim();
        Matcher assignment=Pattern.compile("(?m)^\\h*GEMINI_API_KEY\\h*=\\h*['\"]?([A-Za-z0-9._-]+)['\"]?\\h*(?:#.*)?$").matcher(value);
        if(assignment.find()) value=assignment.group(1);
        if(!value.matches("[A-Za-z0-9._-]{20,256}")) throw new IllegalArgumentException();
        return value;
    }
}

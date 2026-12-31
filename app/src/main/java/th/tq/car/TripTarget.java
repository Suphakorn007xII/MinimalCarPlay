package th.tq.car;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

final class TripTarget {
    private static final String NUMBER="([+-]?\\d+(?:\\.\\d+)?)";
    private static final Pattern PAIR=Pattern.compile(NUMBER+"\\s*,\\s*"+NUMBER);
    final String label;
    final boolean coordinates;

    TripTarget(String input) {
        String text=input.trim();
        if(text.isEmpty() || text.length()>512) throw new IllegalArgumentException();
        Matcher match=PAIR.matcher(text);
        coordinates=match.matches();
        if(coordinates) {
            double lat=Double.parseDouble(match.group(1)),lng=Double.parseDouble(match.group(2));
            if(Math.abs(lat)>90 || Math.abs(lng)>180) throw new IllegalArgumentException();
            label=match.group(1)+","+match.group(2);
        } else label=text;
    }
}

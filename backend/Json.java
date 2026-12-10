/** Tiny JSON helpers (no Collections): escape text, and read values from simple JSON. */
public class Json {

    /** Escapes a string so it can be placed between double quotes in JSON. */
    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            if (c == '"') sb.append("\\\"");
            else if (c == '\\') sb.append("\\\\");
            else if (c == '\n') sb.append("\\n");
            else if (c == '\r') sb.append("\\r");
            else if (c == '\t') sb.append("\\t");
            else if (c < 0x20) sb.append(' ');
            else sb.append(c);
        }
        return sb.toString();
    }

    public static String str(String key, String value) {
        return "\"" + key + "\":\"" + esc(value) + "\"";
    }

    /** Finds "key": "value" in json and returns the unescaped value, or null. */
    public static String extractString(String json, String key) {
        String pattern = "\"" + key + "\"";
        int from = 0;
        while (true) {
            int at = json.indexOf(pattern, from);
            if (at < 0) return null;
            int i = at + pattern.length();
            while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
            if (i < json.length() && json.charAt(i) == ':') {
                i++;
                while (i < json.length() && Character.isWhitespace(json.charAt(i))) i++;
                if (i < json.length() && json.charAt(i) == '"') {
                    return readString(json, i + 1);
                }
            }
            from = at + pattern.length();
        }
    }

    /** Finds "key": 123 in json and returns the number, or -1 if missing. */
    public static int extractInt(String json, String key) {
        String pattern = "\"" + key + "\"";
        int at = json.indexOf(pattern);
        if (at < 0) return -1;
        int i = at + pattern.length();
        while (i < json.length() && (Character.isWhitespace(json.charAt(i)) || json.charAt(i) == ':')) i++;
        int start = i;
        while (i < json.length() && Character.isDigit(json.charAt(i))) i++;
        if (i == start) return -1;
        try {
            return Integer.parseInt(json.substring(start, i));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String readString(String json, int i) {
        StringBuilder sb = new StringBuilder();
        while (i < json.length()) {
            char c = json.charAt(i);
            if (c == '"') return sb.toString();
            if (c == '\\' && i + 1 < json.length()) {
                char n = json.charAt(i + 1);
                if (n == 'n') sb.append('\n');
                else if (n == 't') sb.append('\t');
                else if (n == 'u' && i + 5 < json.length()) {
                    try {
                        sb.append((char) Integer.parseInt(json.substring(i + 2, i + 6), 16));
                    } catch (NumberFormatException e) {
                        sb.append('?');
                    }
                    i += 4;
                } else sb.append(n);
                i += 2;
            } else {
                sb.append(c);
                i++;
            }
        }
        return null;
    }
}

import java.net.URLDecoder;

/** Reads "a=1&b=2" (form or query string) into two plain arrays. No Map is used. */
public class FormData {
    private final String[] keys;
    private final String[] values;
    private int count = 0;

    public FormData(String encoded) {
        String[] pairs = (encoded == null || encoded.isEmpty()) ? new String[0] : encoded.split("&");
        keys = new String[pairs.length];
        values = new String[pairs.length];
        for (int i = 0; i < pairs.length; i++) {
            int eq = pairs[i].indexOf('=');
            String k = eq < 0 ? pairs[i] : pairs[i].substring(0, eq);
            String v = eq < 0 ? "" : pairs[i].substring(eq + 1);
            try {
                keys[count] = URLDecoder.decode(k, "UTF-8");
                values[count] = URLDecoder.decode(v, "UTF-8");
                count++;
            } catch (Exception e) {
                // skip a badly encoded pair
            }
        }
    }

    /** Returns the value for a field name, or "" if it was not sent. */
    public String get(String name) {
        for (int i = 0; i < count; i++) {
            if (keys[i].equals(name)) return values[i];
        }
        return "";
    }
}

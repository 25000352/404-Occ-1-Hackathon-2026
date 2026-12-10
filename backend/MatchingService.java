import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Compares a lost report with a found report.
 *
 * 1. A rule-based score (category, words, location, date) is always calculated.
 * 2. If an API key is set (ILMU_API_KEY) and the pair looks plausible, the
 *    descriptions are sent to an AI model, which returns a score and a reason.
 * 3. If the AI cannot be reached or gives a bad answer, the rule-based result is
 *    used and clearly labelled "Rule-based" so it is never presented as AI.
 *
 * Only item details are sent to the AI. No names, emails or passwords.
 */
public class MatchingService {
    public static final int SUGGEST_THRESHOLD = 40;   // minimum score to suggest a match
    private static final int AI_PREFILTER = 20;       // do not call AI for hopeless pairs

    private static final String[] STOP_WORDS = {
        "the", "and", "with", "for", "was", "were", "has", "have", "had", "near", "from",
        "that", "this", "found", "lost", "item", "some", "very", "its", "his", "her",
        "level", "floor", "left", "area", "around", "inside", "outside", "side"
    };
    // Each row is a group of words that mean the same thing. First word is the main one.
    private static final String[][] SYNONYMS = {
        {"bottle", "flask", "tumbler", "thermos"},
        {"wallet", "purse", "cardholder"},
        {"phone", "smartphone", "iphone", "mobile", "handphone"},
        {"bag", "backpack", "rucksack", "sling"},
        {"card", "id", "matric"},
        {"key", "keys", "keychain", "keyring"},
        {"earphones", "earbuds", "airpods", "headphones", "earphone"},
        {"laptop", "notebook", "macbook"},
        {"black", "dark"},
        {"umbrella", "brolly"},
        {"glasses", "spectacles", "eyeglasses"}
    };

    private final String apiKey;
    private final String model;
    private final String apiUrl;
    private final HttpClient client;
    private int aiFailures = 0;
    private long aiPausedUntil = 0;
    private String lastAiProblem = "";

    public MatchingService() {
        String key = System.getenv("ILMU_API_KEY");
        this.apiKey = (key == null) ? "" : key.trim();
        String m = System.getenv("FINDIT_AI_MODEL");
        this.model = (m == null || m.trim().isEmpty()) ? "ilmu-glm-5.3-flash" : m.trim();
        String url = System.getenv("FINDIT_AI_URL");   // only needed for testing with a fake server
        this.apiUrl = (url == null || url.trim().isEmpty()) ? "https://api.ilmu.ai/anthropic/v1/messages" : url.trim();
        this.client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    public boolean isAiConfigured() { return !apiKey.isEmpty(); }

    /** Text shown on the matches page so it is clear what is doing the matching. */
    public String describeMode() {
        if (!isAiConfigured()) {
            return "Rule-based matching (no AI key set). Set ILMU_API_KEY to use live AI.";
        }
        if (System.currentTimeMillis() < aiPausedUntil) {
            return "Rule-based matching (AI temporarily unreachable: " + lastAiProblem + ")";
        }
        return "Live AI matching (" + model + "), with rule-based fallback.";
    }

    public MatchResult compare(ItemReport lost, ItemReport found) {
        MatchResult rule = ruleBased(lost, found);
        if (!isAiConfigured() || rule.score < AI_PREFILTER
                || System.currentTimeMillis() < aiPausedUntil) {
            return rule;
        }
        try {
            MatchResult ai = askAi(lost, found);
            aiFailures = 0;
            return ai;
        } catch (MatchingServiceException e) {
            aiFailures++;
            lastAiProblem = e.getMessage();
            System.out.println("AI matching failed, using rule-based result: " + e.getMessage());
            if (aiFailures >= 3) {
                aiPausedUntil = System.currentTimeMillis() + 60000; // stop trying for 1 minute
                aiFailures = 0;
            }
            return rule;
        }
    }

    // ------------------------------------------------------------------ AI

    private MatchResult askAi(ItemReport lost, ItemReport found) throws MatchingServiceException {
        String prompt = "You help match lost and found items on a university campus. "
            + "Decide how likely these two reports describe the same physical item, "
            + "considering item type, colour, brand, distinguishing features, location and dates. "
            + "Reply with ONLY a JSON object: {\"score\": <integer 0-100>, \"reason\": \"<one or two short sentences>\"}.\n\n"
            + "LOST REPORT: category=" + lost.getCategory() + "; item=" + lost.getItemName()
            + "; description=" + lost.getDescription() + "; location=" + lost.getLocation()
            + "; date=" + lost.getDate() + "\n"
            + "FOUND REPORT: category=" + found.getCategory() + "; item=" + found.getItemName()
            + "; description=" + found.getDescription() + "; location=" + found.getLocation()
            + "; date=" + found.getDate();

        String body = "{\"model\":\"" + Json.esc(model) + "\",\"max_tokens\":300,"
            + "\"messages\":[{\"role\":\"user\",\"content\":\"" + Json.esc(prompt) + "\"}]}";

        try {
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(apiUrl))
                .timeout(Duration.ofSeconds(15))
                .header("content-type", "application/json")
                .header("x-api-key", apiKey)
                .header("anthropic-version", "2023-06-01")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

            if (response.statusCode() != 200) {
                throw new MatchingServiceException("AI service returned status " + response.statusCode());
            }
            // The model's answer is the "text" field; it should itself be a small JSON object.
            String text = Json.extractString(response.body(), "text");
            if (text == null) throw new MatchingServiceException("AI response had no text");
            int open = text.indexOf('{');
            int close = text.lastIndexOf('}');
            if (open < 0 || close < open) throw new MatchingServiceException("AI response was not JSON");
            String answer = text.substring(open, close + 1);

            int score = Json.extractInt(answer, "score");
            String reason = Json.extractString(answer, "reason");
            if (score < 0 || score > 100 || reason == null || reason.trim().isEmpty()) {
                throw new MatchingServiceException("AI response was invalid");
            }
            reason = reason.trim().replace("|", "/").replace("\n", " ");
            if (reason.length() > 300) reason = reason.substring(0, 300);
            return new MatchResult(score, reason, "AI");
        } catch (MatchingServiceException e) {
            throw e;
        } catch (Exception e) {
            throw new MatchingServiceException("AI service could not be reached");
        }
    }

    // ----------------------------------------------------------- rule-based

    public MatchResult ruleBased(ItemReport lost, ItemReport found) {
        StringBuilder why = new StringBuilder();
        int score = 0;

        if (lost.getCategory().equalsIgnoreCase(found.getCategory())) {
            score += 20;
            why.append("Same category (").append(lost.getCategory()).append("). ");
        }

        String[] a = tokens(lost.getItemName() + " " + lost.getDescription());
        String[] b = tokens(found.getItemName() + " " + found.getDescription());
        String shared = sharedWords(a, b);
        int commonWords = countShared(a, b);
        if (a.length > 0 && b.length > 0 && commonWords > 0) {
            double dice = (2.0 * commonWords) / (a.length + b.length);
            score += (int) Math.round(Math.min(1.0, dice * 1.6) * 45);
            why.append("Shared words: ").append(shared).append(". ");
        }

        String[] la = tokens(lost.getLocation());
        String[] lb = tokens(found.getLocation());
        int commonPlace = countShared(la, lb);
        if (commonPlace > 0) {
            double dice = (2.0 * commonPlace) / (la.length + lb.length);
            score += (int) Math.round(Math.max(0.75, dice) * 20);
            why.append("Similar location (").append(lost.getLocation()).append(" / ")
               .append(found.getLocation()).append("). ");
        }

        try {
            long days = ChronoUnit.DAYS.between(LocalDate.parse(lost.getDate()), LocalDate.parse(found.getDate()));
            if (days >= 0 && days <= 3) { score += 15; why.append("Found within 3 days of being lost."); }
            else if (days > 3 && days <= 14) { score += 10; why.append("Found within two weeks of being lost."); }
            else if (days > 14 && days <= 30) { score += 5; why.append("Found within a month of being lost."); }
        } catch (Exception e) {
            // ignore a bad date; it just adds no points
        }

        if (score > 100) score = 100;
        String explanation = why.toString().trim();
        if (explanation.isEmpty()) explanation = "Very little in common.";
        return new MatchResult(score, explanation, "Rule-based");
    }

    /** Lower-case words (3+ letters), stop words removed, synonyms replaced by the main word. */
    private String[] tokens(String text) {
        String[] raw = text.toLowerCase().replaceAll("[^a-z0-9]+", " ").trim().split(" ");
        String[] out = new String[raw.length];
        int n = 0;
        for (int i = 0; i < raw.length; i++) {
            String w = raw[i];
            if (w.length() < 3 || isStopWord(w)) continue;
            out[n++] = canonical(w);
        }
        String[] result = new String[n];
        for (int i = 0; i < n; i++) result[i] = out[i];
        return result;
    }

    private boolean isStopWord(String w) {
        for (int i = 0; i < STOP_WORDS.length; i++) {
            if (STOP_WORDS[i].equals(w)) return true;
        }
        return false;
    }

    private String canonical(String w) {
        for (int i = 0; i < SYNONYMS.length; i++) {
            for (int j = 0; j < SYNONYMS[i].length; j++) {
                if (SYNONYMS[i][j].equals(w)) return SYNONYMS[i][0];
            }
        }
        return w;
    }

    private boolean contains(String[] list, String word) {
        for (int i = 0; i < list.length; i++) {
            if (list[i] != null && list[i].equals(word)) return true;
        }
        return false;
    }

    private int countShared(String[] a, String[] b) {
        int count = 0;
        for (int i = 0; i < a.length; i++) {
            if (contains(b, a[i])) count++;
        }
        return count;
    }

    private String sharedWords(String[] a, String[] b) {
        StringBuilder sb = new StringBuilder();
        String[] seen = new String[a.length];
        int seenCount = 0;
        for (int i = 0; i < a.length; i++) {
            if (contains(b, a[i]) && !contains(seen, a[i]) && seenCount < 6) {
                seen[seenCount++] = a[i];
                if (sb.length() > 0) sb.append(", ");
                sb.append(a[i]);
            }
        }
        return sb.toString();
    }
}

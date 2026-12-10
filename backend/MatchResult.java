/** The outcome of comparing one lost report with one found report. */
public class MatchResult {
    public final int score;
    public final String explanation;
    public final String method;

    public MatchResult(int score, String explanation, String method) {
        this.score = score;
        this.explanation = explanation;
        this.method = method;
    }
}

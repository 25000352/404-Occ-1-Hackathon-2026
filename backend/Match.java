/** A possible lost/found pair suggested by the matching service. */
public class Match {
    private final String matchID;
    private final String lostID;
    private final String foundID;
    private final int score;           // 0-100
    private final String method;       // "AI" or "Rule-based"
    private final String explanation;
    private String status;             // Suggested, Approved or Rejected
    // Contact-number reveal: set to true when that student runs the AI check themselves
    private boolean lostRevealed;      // the owner of the lost report may see the finder's contact
    private boolean foundRevealed;     // the owner of the found report may see the loser's contact

    public Match(String matchID, String lostID, String foundID, int score,
                 String method, String explanation, String status) {
        this(matchID, lostID, foundID, score, method, explanation, status, false, false);
    }

    public Match(String matchID, String lostID, String foundID, int score,
                 String method, String explanation, String status,
                 boolean lostRevealed, boolean foundRevealed) {
        this.matchID = matchID;
        this.lostID = lostID;
        this.foundID = foundID;
        this.score = score;
        this.method = method;
        this.explanation = explanation;
        this.status = status;
        this.lostRevealed = lostRevealed;
        this.foundRevealed = foundRevealed;
    }

    public String getMatchID() { return matchID; }
    public String getLostID() { return lostID; }
    public String getFoundID() { return foundID; }
    public int getScore() { return score; }
    public String getMethod() { return method; }
    public String getExplanation() { return explanation; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    /** yourRole is "lost" or "found": has that student run the AI check for this match? */
    public boolean isRevealedTo(String yourRole) {
        return yourRole.equals("lost") ? lostRevealed : yourRole.equals("found") && foundRevealed;
    }

    /** Returns true if this call changed anything. */
    public boolean revealTo(String yourRole) {
        if (isRevealedTo(yourRole)) return false;
        if (yourRole.equals("lost")) lostRevealed = true;
        else if (yourRole.equals("found")) foundRevealed = true;
        else return false;
        return true;
    }

    /** One line of matches.txt. */
    public String toFileString() {
        return matchID + "|" + lostID + "|" + foundID + "|" + score + "|" + method
                + "|" + explanation + "|" + status + "|" + lostRevealed + "|" + foundRevealed;
    }
}

/** A logged-in session: a random token that belongs to one user. */
public class Session {
    private final String token;
    private final String userID;

    public Session(String token, String userID) {
        this.token = token;
        this.userID = userID;
    }

    public String getToken() { return token; }
    public String getUserID() { return userID; }
}

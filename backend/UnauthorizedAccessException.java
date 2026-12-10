/** Thrown when a user is not logged in (401) or not allowed to do an action (403). */
public class UnauthorizedAccessException extends Exception {
    private final int status;

    public UnauthorizedAccessException(String message, int status) {
        super(message);
        this.status = status;
    }

    public int getStatus() {
        return status;
    }
}

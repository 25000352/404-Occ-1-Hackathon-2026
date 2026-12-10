import java.security.MessageDigest;
import java.security.SecureRandom;

/** Abstract parent of Student and Admin. Subclasses override the abstract methods. */
public abstract class User {
    protected String userID;
    protected String studentID;
    protected String name;
    protected String email;
    protected String phone;
    protected String salt;
    protected String passwordHash;

    public User(String userID, String studentID, String name, String email, String phone,
                String salt, String passwordHash) {
        this.userID = userID;
        this.studentID = studentID;
        this.name = name;
        this.email = email;
        this.phone = phone;
        this.salt = salt;
        this.passwordHash = passwordHash;
    }

    // ----- Polymorphic methods: each subclass behaves differently -----
    public abstract String getRole();              // "STUDENT" or "ADMIN"
    public abstract boolean canViewAllReports();   // admin sees everything
    public abstract String getHomePage();          // page opened after login

    public String getUserID() { return userID; }
    public String getStudentID() { return studentID; }
    public String getName() { return name; }
    public String getEmail() { return email; }
    public String getPhone() { return phone; }

    public boolean passwordMatches(String password) {
        return hash(salt + password).equals(passwordHash);
    }

    /** One line of users.txt: ROLE|userID|studentID|name|email|phone|salt|passwordHash */
    public String toFileString() {
        return getRole() + "|" + userID + "|" + studentID + "|" + name + "|"
                + email + "|" + phone + "|" + salt + "|" + passwordHash;
    }

    public static String hash(String text) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] bytes = md.digest(text.getBytes("UTF-8"));
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < bytes.length; i++) {
                sb.append(String.format("%02x", bytes[i]));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 not available");
        }
    }

    public static String randomHex(int bytes) {
        SecureRandom random = new SecureRandom();
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < bytes; i++) {
            sb.append(String.format("%02x", random.nextInt(256)));
        }
        return sb.toString();
    }
}

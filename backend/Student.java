/** A student: can report items and see only their own reports and matches. */
public class Student extends User {
    public Student(String userID, String studentID, String name, String email, String phone,
                   String salt, String passwordHash) {
        super(userID, studentID, name, email, phone, salt, passwordHash);
    }

    @Override
    public String getRole() { return "STUDENT"; }

    @Override
    public boolean canViewAllReports() { return false; }

    @Override
    public String getHomePage() { return "dashboard.html"; }
}

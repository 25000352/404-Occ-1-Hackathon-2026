/** An administrator: can see all reports, change statuses and review matches. */
public class Admin extends User {
    public Admin(String userID, String studentID, String name, String email, String phone,
                 String salt, String passwordHash) {
        super(userID, studentID, name, email, phone, salt, passwordHash);
    }

    @Override
    public String getRole() { return "ADMIN"; }

    @Override
    public boolean canViewAllReports() { return true; }

    @Override
    public String getHomePage() { return "admin.html"; }
}

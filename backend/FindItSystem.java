import java.io.File;
import java.io.FileOutputStream;
import java.time.LocalDate;

/**
 * The main manager. It owns the arrays and their counters (no ArrayList / HashMap)
 * and enforces every business rule. All public methods that touch the data are
 * synchronized because the matching runs on a background thread.
 */
public class FindItSystem {
    public static final int MAX_USERS = 500;
    public static final int MAX_REPORTS = 1000;
    public static final int MAX_MATCHES = 3000;
    public static final int MAX_SESSIONS = 200;
    public static final int MAX_IMAGE_BYTES = 2 * 1024 * 1024;

    public static final String[] CATEGORIES = {
        "Electronics", "Personal Belongings", "Documents", "Clothing", "Accessories", "Others"
    };
    public static final String[] STATUSES = {"Pending", "Matched", "Resolved"};

    // ---- Plain arrays, each with its own counter ----
    private final User[] users = new User[MAX_USERS];
    private int userCount = 0;
    private final LostItem[] lostItems = new LostItem[MAX_REPORTS];
    private int lostCount = 0;
    private final FoundItem[] foundItems = new FoundItem[MAX_REPORTS];
    private int foundCount = 0;
    private final Match[] matches = new Match[MAX_MATCHES];
    private int matchCount = 0;
    private final Session[] sessions = new Session[MAX_SESSIONS];
    private int sessionCount = 0;

    private int nextUserNo = 1, nextLostNo = 1, nextFoundNo = 1, nextMatchNo = 1;

    private final FileManager files;
    private final MatchingService matcher;

    public FindItSystem(FileManager files, MatchingService matcher) {
        this.files = files;
        this.matcher = matcher;
    }

    public MatchingService getMatcher() { return matcher; }
    public FileManager getFiles() { return files; }

    // ================================================================ startup

    /** Rebuilds the arrays from the text files and sets each counter. */
    public synchronized void loadAll() {
        userCount = files.loadUsers(users);
        lostCount = files.loadLostItems(lostItems);
        foundCount = files.loadFoundItems(foundItems);
        matchCount = files.loadMatches(matches);

        for (int i = 0; i < userCount; i++) nextUserNo = Math.max(nextUserNo, numberOf(users[i].getUserID()) + 1);
        for (int i = 0; i < lostCount; i++) nextLostNo = Math.max(nextLostNo, numberOf(lostItems[i].getItemID()) + 1);
        for (int i = 0; i < foundCount; i++) nextFoundNo = Math.max(nextFoundNo, numberOf(foundItems[i].getItemID()) + 1);
        for (int i = 0; i < matchCount; i++) nextMatchNo = Math.max(nextMatchNo, numberOf(matches[i].getMatchID()) + 1);

        ensureAdminExists();
        System.out.println("Loaded " + userCount + " users, " + lostCount + " lost reports, "
                + foundCount + " found reports, " + matchCount + " matches.");
    }

    private int numberOf(String id) {
        try {
            return Integer.parseInt(id.substring(1));
        } catch (Exception e) {
            return 0;
        }
    }

    private void ensureAdminExists() {
        for (int i = 0; i < userCount; i++) {
            if (users[i].getRole().equals("ADMIN")) return;
        }
        String salt = User.randomHex(8);
        users[userCount++] = new Admin(newUserID(), "-", "System Admin", "admin@findit.com", "-",
                salt, User.hash(salt + "Admin123!"));
        files.saveUsers(users, userCount);
        System.out.println("Created default admin account: admin@findit.com / Admin123!");
    }

    private String newUserID() { return "U" + String.format("%03d", nextUserNo++); }

    // ============================================================ accounts

    public synchronized Student registerStudent(String name, String studentID, String email,
            String phone, String password, String confirm)
            throws InvalidRegistrationException, DuplicateUserException, ArrayFullException {
        name = clean(name, 60);
        studentID = clean(studentID, 20);
        email = clean(email, 80).toLowerCase();
        phone = clean(phone, 20);

        if (name.isEmpty()) throw new InvalidRegistrationException("Full name is required.");
        if (!studentID.matches("[A-Za-z0-9]{4,20}")) {
            throw new InvalidRegistrationException("Student ID must be 4-20 letters or numbers.");
        }
        if (!email.matches("[^@\\s]+@[^@\\s]+\\.[^@\\s]+")) {
            throw new InvalidRegistrationException("Enter a valid email address.");
        }
        // contact number: optional +, then digits with optional spaces or dashes (8-15 digits)
        if (!phone.matches("\\+?[0-9][0-9 \\-]*") || phone.replaceAll("[^0-9]", "").length() < 8
                || phone.replaceAll("[^0-9]", "").length() > 15) {
            throw new InvalidRegistrationException("Enter a valid contact number (8-15 digits, e.g. 012-3456789).");
        }
        if (password == null || password.length() < 8) {
            throw new InvalidRegistrationException("Password must contain at least 8 characters.");
        }
        if (!password.equals(confirm)) throw new InvalidRegistrationException("Passwords do not match.");

        for (int i = 0; i < userCount; i++) {
            if (users[i].getEmail().equalsIgnoreCase(email)) {
                throw new DuplicateUserException("This email is already registered.");
            }
            if (users[i].getStudentID().equalsIgnoreCase(studentID)) {
                throw new DuplicateUserException("This student ID is already registered.");
            }
        }
        if (userCount >= users.length) throw new ArrayFullException("User storage is full.");

        String salt = User.randomHex(8);
        Student s = new Student(newUserID(), studentID, name, email, phone, salt, User.hash(salt + password));
        users[userCount] = s;
        userCount++;
        files.saveUsers(users, userCount);
        return s;
    }

    public synchronized Session login(String email, String password) throws InvalidLoginException {
        User u = findUserByEmail(clean(email, 80));
        if (u == null || password == null || !u.passwordMatches(password)) {
            throw new InvalidLoginException("Invalid email or password.");
        }
        if (sessionCount >= sessions.length) removeSessionAt(0);   // drop the oldest session
        Session s = new Session(User.randomHex(16), u.getUserID());
        sessions[sessionCount++] = s;
        return s;
    }

    public synchronized void logout(String token) {
        for (int i = 0; i < sessionCount; i++) {
            if (sessions[i].getToken().equals(token)) {
                removeSessionAt(i);
                return;
            }
        }
    }

    /** Removing from an array: shift later elements left, then decrease the counter. */
    private void removeSessionAt(int index) {
        for (int i = index; i < sessionCount - 1; i++) sessions[i] = sessions[i + 1];
        sessions[sessionCount - 1] = null;
        sessionCount--;
    }

    public synchronized User requireUser(String token) throws UnauthorizedAccessException {
        if (token != null) {
            for (int i = 0; i < sessionCount; i++) {
                if (sessions[i].getToken().equals(token)) {
                    User u = findUserByID(sessions[i].getUserID());
                    if (u != null) return u;
                }
            }
        }
        throw new UnauthorizedAccessException("Please log in first.", 401);
    }

    public void requireAdmin(User u) throws UnauthorizedAccessException {
        if (!u.getRole().equals("ADMIN")) throw new UnauthorizedAccessException("Admin access only.", 403);
    }

    public void requireStudent(User u) throws UnauthorizedAccessException {
        if (!u.getRole().equals("STUDENT")) {
            throw new UnauthorizedAccessException("Only students can submit reports.", 403);
        }
    }

    public synchronized User findUserByEmail(String email) {
        for (int i = 0; i < userCount; i++) {
            if (users[i].getEmail().equalsIgnoreCase(email)) return users[i];
        }
        return null;
    }

    public synchronized User findUserByID(String id) {
        for (int i = 0; i < userCount; i++) {
            if (users[i].getUserID().equals(id)) return users[i];
        }
        return null;
    }

    public synchronized int countStudents() {
        int n = 0;
        for (int i = 0; i < userCount; i++) if (users[i].getRole().equals("STUDENT")) n++;
        return n;
    }

    // ============================================================= reports

    public synchronized LostItem submitLost(User user, String name, String category,
            String description, String location, String date)
            throws UnauthorizedAccessException, InvalidItemReportException, ArrayFullException {
        requireStudent(user);
        String[] f = validateReport(name, category, description, location, date, "lost");
        if (lostCount >= lostItems.length) throw new ArrayFullException("Lost-item storage is full.");
        LostItem item = new LostItem("L" + String.format("%03d", nextLostNo++), f[0], f[1], f[2], f[3],
                f[4], user.getUserID(), "Pending", "-", System.currentTimeMillis());
        lostItems[lostCount] = item;
        lostCount++;
        files.saveLostItems(lostItems, lostCount);
        return item;
    }

    public synchronized FoundItem submitFound(User user, String name, String category,
            String description, String location, String date)
            throws UnauthorizedAccessException, InvalidItemReportException, ArrayFullException {
        requireStudent(user);
        String[] f = validateReport(name, category, description, location, date, "found");
        if (foundCount >= foundItems.length) throw new ArrayFullException("Found-item storage is full.");
        FoundItem item = new FoundItem("F" + String.format("%03d", nextFoundNo++), f[0], f[1], f[2], f[3],
                f[4], user.getUserID(), "Pending", "-", System.currentTimeMillis());
        foundItems[foundCount] = item;
        foundCount++;
        files.saveFoundItems(foundItems, foundCount);
        return item;
    }

    /** Checks every required field. Returns the cleaned values: name, category, description, location, date. */
    private String[] validateReport(String name, String category, String description,
            String location, String date, String kind) throws InvalidItemReportException {
        name = clean(name, 60);
        category = clean(category, 40);
        description = clean(description, 500);
        location = clean(location, 100);
        date = clean(date, 10);

        if (name.isEmpty()) throw new InvalidItemReportException("Item name is required.");
        if (category.isEmpty()) throw new InvalidItemReportException("Item category is required.");
        boolean validCategory = false;
        for (int i = 0; i < CATEGORIES.length; i++) if (CATEGORIES[i].equals(category)) validCategory = true;
        if (!validCategory) throw new InvalidItemReportException("Choose a category from the list.");
        if (location.isEmpty()) throw new InvalidItemReportException("Location " + kind + " is required.");
        if (date.isEmpty()) throw new InvalidItemReportException("Date " + kind + " is required.");
        if (description.isEmpty()) throw new InvalidItemReportException("Item description is required.");
        if (description.length() < 10) {
            throw new InvalidItemReportException("Describe the item in at least 10 characters (colour, brand, features).");
        }
        try {
            if (LocalDate.parse(date).isAfter(LocalDate.now())) {
                throw new InvalidItemReportException("Date " + kind + " cannot be in the future.");
            }
        } catch (java.time.format.DateTimeParseException e) {
            throw new InvalidItemReportException("Date must be in YYYY-MM-DD format.");
        }
        return new String[] {name, category, description, location, date};
    }

    public synchronized ItemReport findReport(String id) throws ReportNotFoundException {
        if (id != null && id.length() > 1) {
            if (id.charAt(0) == 'L') {
                for (int i = 0; i < lostCount; i++) if (lostItems[i].getItemID().equals(id)) return lostItems[i];
            } else if (id.charAt(0) == 'F') {
                for (int i = 0; i < foundCount; i++) if (foundItems[i].getItemID().equals(id)) return foundItems[i];
            }
        }
        throw new ReportNotFoundException("Report not found.");
    }

    /** A student may only reach their own reports; to them anyone else's report does not exist. */
    private ItemReport findAccessibleReport(User user, String id) throws ReportNotFoundException {
        ItemReport r = findReport(id);
        if (!user.canViewAllReports() && !r.getUserID().equals(user.getUserID())) {
            throw new ReportNotFoundException("Report not found.");
        }
        return r;
    }

    /** Reports this user manages: a student's own, or everything for an admin. Newest first. */
    public synchronized ItemReport[] reportsFor(User user) {
        return gather(user.canViewAllReports() ? null : user.getUserID());
    }

    /** Every report on campus (for the public "All Reports" page), newest first. */
    public synchronized ItemReport[] browseAll() {
        return gather(null);
    }

    /** Lost and found reports merged into one ItemReport[]; ownerID null means everyone's. */
    private ItemReport[] gather(String ownerID) {
        ItemReport[] all = new ItemReport[lostCount + foundCount];
        int n = 0;
        for (int i = 0; i < lostCount; i++) {
            if (ownerID == null || lostItems[i].getUserID().equals(ownerID)) all[n++] = lostItems[i];
        }
        for (int i = 0; i < foundCount; i++) {
            if (ownerID == null || foundItems[i].getUserID().equals(ownerID)) all[n++] = foundItems[i];
        }
        for (int i = 1; i < n; i++) {                       // insertion sort, newest first
            ItemReport key = all[i];
            int j = i - 1;
            while (j >= 0 && all[j].getCreated() < key.getCreated()) {
                all[j + 1] = all[j];
                j--;
            }
            all[j + 1] = key;
        }
        ItemReport[] result = new ItemReport[n];
        for (int i = 0; i < n; i++) result[i] = all[i];
        return result;
    }

    public synchronized void updateStatus(User admin, String id, String status)
            throws UnauthorizedAccessException, ReportNotFoundException, InvalidItemReportException {
        requireAdmin(admin);
        boolean valid = false;
        for (int i = 0; i < STATUSES.length; i++) if (STATUSES[i].equals(status)) valid = true;
        if (!valid) throw new InvalidItemReportException("Status must be Pending, Matched or Resolved.");
        ItemReport r = findReport(id);
        r.setStatus(status);
        saveReports();
    }

    /**
     * A student marks their own report as Resolved (the item was found / returned) or back
     * to Pending (still missing). "Matched" can only be set by an admin approving a match.
     */
    public synchronized void updateOwnStatus(User user, String id, String status)
            throws UnauthorizedAccessException, ReportNotFoundException, InvalidItemReportException {
        requireStudent(user);
        ItemReport r = findAccessibleReport(user, id);
        if (!status.equals("Pending") && !status.equals("Resolved")) {
            throw new InvalidItemReportException("You can only mark a report as Pending or Resolved.");
        }
        if (status.equals("Pending") && r.getStatus().equals("Matched")) {
            throw new InvalidItemReportException("A matched report can only be closed (resolved). Ask an admin to reopen it.");
        }
        r.setStatus(status);
        if (status.equals("Resolved")) {
            // a resolved report must not keep waiting for admin review
            for (int i = 0; i < matchCount; i++) {
                if (matches[i].getStatus().equals("Suggested")
                        && (matches[i].getLostID().equals(id) || matches[i].getFoundID().equals(id))) {
                    matches[i].setStatus("Rejected");
                }
            }
            files.saveMatches(matches, matchCount);
        }
        saveReports();
    }

    public synchronized void deleteReport(User user, String id)
            throws UnauthorizedAccessException, ReportNotFoundException {
        ItemReport r = findAccessibleReport(user, id);
        if (!user.canViewAllReports() && !r.getStatus().equals("Pending")) {
            throw new UnauthorizedAccessException("Only pending reports can be deleted.", 403);
        }
        // remove every match that uses this report (shift left, decrease counter)
        for (int i = matchCount - 1; i >= 0; i--) {
            if (matches[i].getLostID().equals(id) || matches[i].getFoundID().equals(id)) removeMatchAt(i);
        }
        if (r.hasImage()) new File(getUploadsDir(), r.getImageFile()).delete();

        if (r.getType().equals("Lost")) {
            for (int i = 0; i < lostCount; i++) {
                if (lostItems[i].getItemID().equals(id)) {
                    for (int j = i; j < lostCount - 1; j++) lostItems[j] = lostItems[j + 1];
                    lostItems[lostCount - 1] = null;
                    lostCount--;
                    break;
                }
            }
        } else {
            for (int i = 0; i < foundCount; i++) {
                if (foundItems[i].getItemID().equals(id)) {
                    for (int j = i; j < foundCount - 1; j++) foundItems[j] = foundItems[j + 1];
                    foundItems[foundCount - 1] = null;
                    foundCount--;
                    break;
                }
            }
        }
        saveReports();
        files.saveMatches(matches, matchCount);
    }

    private void removeMatchAt(int index) {
        for (int i = index; i < matchCount - 1; i++) matches[i] = matches[i + 1];
        matches[matchCount - 1] = null;
        matchCount--;
    }

    private void saveReports() {
        files.saveLostItems(lostItems, lostCount);
        files.saveFoundItems(foundItems, foundCount);
    }

    // ============================================================== images

    public File getUploadsDir() {
        File dir = new File(files.getDataDir(), "uploads");
        if (!dir.exists()) dir.mkdirs();
        return dir;
    }

    public synchronized void attachImage(User user, String id, byte[] data, String contentType)
            throws UnauthorizedAccessException, ReportNotFoundException, InvalidItemReportException {
        ItemReport r = findAccessibleReport(user, id);
        String ext;
        if ("image/png".equals(contentType)) ext = "png";
        else if ("image/jpeg".equals(contentType)) ext = "jpg";
        else if ("image/gif".equals(contentType)) ext = "gif";
        else if ("image/webp".equals(contentType)) ext = "webp";
        else throw new InvalidItemReportException("Please upload a PNG, JPG, GIF or WEBP image.");
        if (data.length == 0) throw new InvalidItemReportException("The image file is empty.");
        if (data.length > MAX_IMAGE_BYTES) throw new InvalidItemReportException("Image must be 2 MB or smaller.");

        String fileName = id + "." + ext;
        try (FileOutputStream out = new FileOutputStream(new File(getUploadsDir(), fileName))) {
            out.write(data);
        } catch (Exception e) {
            throw new InvalidItemReportException("The image could not be saved.");
        }
        r.setImageFile(fileName);
        saveReports();
    }

    // ============================================================= matching

    private boolean matchExists(String lostID, String foundID) {
        for (int i = 0; i < matchCount; i++) {
            if (matches[i].getLostID().equals(lostID) && matches[i].getFoundID().equals(foundID)) return true;
        }
        return false;
    }

    /**
     * Compares one pending report with every pending report of the opposite type and
     * stores new suggestions. The slow comparison (possibly an AI call) runs outside
     * the lock so the rest of the system keeps working. Returns the number of new matches.
     */
    public int runMatchingFor(String reportID) {
        ItemReport subject;
        ItemReport[] candidates = new ItemReport[MAX_REPORTS];
        int n = 0;

        synchronized (this) {
            try {
                subject = findReport(reportID);
            } catch (ReportNotFoundException e) {
                return 0;
            }
            if (!subject.getStatus().equals("Pending")) return 0;
            boolean subjectIsLost = subject.getType().equals("Lost");
            int limit = subjectIsLost ? foundCount : lostCount;
            for (int i = 0; i < limit; i++) {
                ItemReport other = subjectIsLost ? foundItems[i] : lostItems[i];
                String lostID = subjectIsLost ? subject.getItemID() : other.getItemID();
                String foundID = subjectIsLost ? other.getItemID() : subject.getItemID();
                if (other.getStatus().equals("Pending")
                        && !other.getUserID().equals(subject.getUserID())
                        && !matchExists(lostID, foundID)) {
                    candidates[n++] = other;
                }
            }
        }

        MatchResult[] results = new MatchResult[n];
        for (int i = 0; i < n; i++) {
            results[i] = subject.getType().equals("Lost")
                    ? matcher.compare(subject, candidates[i])
                    : matcher.compare(candidates[i], subject);
        }

        int added = 0;
        synchronized (this) {
            for (int i = 0; i < n; i++) {
                if (results[i].score < MatchingService.SUGGEST_THRESHOLD) continue;
                String lostID = subject.getType().equals("Lost") ? subject.getItemID() : candidates[i].getItemID();
                String foundID = subject.getType().equals("Lost") ? candidates[i].getItemID() : subject.getItemID();
                try {
                    findReport(lostID);
                    findReport(foundID);
                } catch (ReportNotFoundException e) {
                    continue;   // a report was deleted while we were comparing
                }
                if (matchExists(lostID, foundID)) continue;
                if (matchCount >= matches.length) break;
                matches[matchCount++] = new Match("M" + String.format("%03d", nextMatchNo++), lostID, foundID,
                        results[i].score, results[i].method, results[i].explanation, "Suggested");
                added++;
            }
            if (added > 0) files.saveMatches(matches, matchCount);
        }
        return added;
    }

    /** Re-checks every pending report of a student (or of everyone, for an admin). */
    public int runMatchingForUser(User user) {
        String[] ids;
        synchronized (this) {
            ItemReport[] mine = reportsFor(user);
            ids = new String[mine.length];
            for (int i = 0; i < mine.length; i++) ids[i] = mine[i].getItemID();
        }
        int added = 0;
        for (int i = 0; i < ids.length; i++) added += runMatchingFor(ids[i]);
        if (!user.canViewAllReports()) revealContactsTo(user);   // the student ran the check themselves
        return added;
    }

    /**
     * Business rule: once a student has run the AI check, they can see the contact number of
     * the other student in every match that involves one of their own reports (not rejected ones).
     * The automatic background check after submitting a report does NOT reveal anything.
     */
    private synchronized void revealContactsTo(User student) {
        boolean changed = false;
        for (int i = 0; i < matchCount; i++) {
            Match m = matches[i];
            if (m.getStatus().equals("Rejected")) continue;
            try {
                if (findReport(m.getLostID()).getUserID().equals(student.getUserID())) {
                    changed |= m.revealTo("lost");
                }
                if (findReport(m.getFoundID()).getUserID().equals(student.getUserID())) {
                    changed |= m.revealTo("found");
                }
            } catch (ReportNotFoundException e) {
                // match refers to a missing report; ignore it
            }
        }
        if (changed) files.saveMatches(matches, matchCount);
    }

    /** Matches this user may see, best score first. Students never see rejected matches. */
    public synchronized Match[] matchesFor(User user) {
        Match[] temp = new Match[matchCount];
        int n = 0;
        for (int i = 0; i < matchCount; i++) {
            Match m = matches[i];
            if (user.canViewAllReports()) {
                temp[n++] = m;
            } else if (!m.getStatus().equals("Rejected")) {
                try {
                    if (findReport(m.getLostID()).getUserID().equals(user.getUserID())
                            || findReport(m.getFoundID()).getUserID().equals(user.getUserID())) {
                        temp[n++] = m;
                    }
                } catch (ReportNotFoundException e) {
                    // match refers to a missing report; ignore it
                }
            }
        }
        for (int i = 1; i < n; i++) {                       // insertion sort, highest score first
            Match key = temp[i];
            int j = i - 1;
            while (j >= 0 && temp[j].getScore() < key.getScore()) {
                temp[j + 1] = temp[j];
                j--;
            }
            temp[j + 1] = key;
        }
        Match[] result = new Match[n];
        for (int i = 0; i < n; i++) result[i] = temp[i];
        return result;
    }

    public synchronized void reviewMatch(User admin, String matchID, String decision)
            throws UnauthorizedAccessException, MatchNotFoundException, InvalidItemReportException {
        requireAdmin(admin);
        Match m = null;
        for (int i = 0; i < matchCount; i++) if (matches[i].getMatchID().equals(matchID)) m = matches[i];
        if (m == null) throw new MatchNotFoundException("Match not found.");
        if (!m.getStatus().equals("Suggested")) {
            throw new InvalidItemReportException("This match has already been reviewed.");
        }
        if (decision.equals("approve")) {
            m.setStatus("Approved");
            try {
                ItemReport lost = findReport(m.getLostID());
                ItemReport found = findReport(m.getFoundID());
                if (lost.getStatus().equals("Pending")) lost.setStatus("Matched");
                if (found.getStatus().equals("Pending")) found.setStatus("Matched");
                saveReports();
            } catch (ReportNotFoundException e) {
                throw new InvalidItemReportException("One of the reports no longer exists.");
            }
        } else if (decision.equals("reject")) {
            m.setStatus("Rejected");
        } else {
            throw new InvalidItemReportException("Decision must be approve or reject.");
        }
        files.saveMatches(matches, matchCount);
    }

    public synchronized int countPendingMatches() {
        int n = 0;
        for (int i = 0; i < matchCount; i++) if (matches[i].getStatus().equals("Suggested")) n++;
        return n;
    }

    // =============================================================== helpers

    /** Trims, limits the length, and removes characters that would break the text-file format. */
    public static String clean(String s, int max) {
        if (s == null) return "";
        s = s.trim().replace('|', '/').replaceAll("[\\r\\n\\t]+", " ");
        if (s.length() > max) s = s.substring(0, max);
        return s;
    }
}

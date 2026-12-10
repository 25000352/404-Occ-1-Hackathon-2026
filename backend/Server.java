import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * Application entry point. Starts a small HTTP server that
 *   1. serves the HTML/CSS/JS files from the frontend folder, and
 *   2. answers the /api/... requests that the JavaScript pages send.
 * Every rule is enforced here in Java; the browser only displays results.
 */
public class Server {
    private static FindItSystem system;
    private static File frontendDir;

    public static void main(String[] args) throws Exception {
        File root = new File(System.getProperty("user.dir"));
        if (!new File(root, "frontend").isDirectory() && root.getParentFile() != null
                && new File(root.getParentFile(), "frontend").isDirectory()) {
            root = root.getParentFile();          // started from inside backend/
        }
        frontendDir = new File(root, "frontend");
        int port = 8080;
        String envPort = System.getenv("PORT");
        if (envPort != null && envPort.matches("\\d{2,5}")) port = Integer.parseInt(envPort);

        // Startup sequence: create the helpers, then load every text file into the arrays.
        FileManager files = new FileManager(new File(root, "data"));
        system = new FindItSystem(files, new MatchingService());
        system.loadAll();
        System.out.println("Matching: " + system.getMatcher().describeMode());

        HttpServer server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/", Server::handle);
        server.start();
        System.out.println("FindIt Campus is running. Open http://localhost:" + port);
    }

    // ================================================================ routing

    private static void handle(HttpExchange ex) {
        try {
            addCors(ex);
            String method = ex.getRequestMethod();
            String path = ex.getRequestURI().getPath();
            if (method.equals("OPTIONS")) {
                ex.sendResponseHeaders(204, -1);
                ex.close();
                return;
            }
            if (path.startsWith("/api/")) {
                try {
                    route(ex, method, path);
                } catch (InvalidLoginException e) {
                    error(ex, 401, e);
                } catch (UnauthorizedAccessException e) {
                    error(ex, e.getStatus(), e);
                } catch (InvalidRegistrationException | InvalidItemReportException e) {
                    error(ex, 400, e);
                } catch (DuplicateUserException e) {
                    error(ex, 409, e);
                } catch (ReportNotFoundException | MatchNotFoundException e) {
                    error(ex, 404, e);
                } catch (ArrayFullException e) {
                    error(ex, 503, e);
                } catch (Exception e) {
                    e.printStackTrace();
                    error(ex, 500, new Exception("Unexpected server error."));
                }
            } else {
                serveFile(ex, path);
            }
        } catch (Exception e) {
            ex.close();
        }
    }

    private static void route(HttpExchange ex, String method, String path) throws Exception {
        boolean post = method.equals("POST");
        boolean get = method.equals("GET");

        if (path.equals("/api/register") && post) { register(ex); return; }
        if (path.equals("/api/login") && post) { login(ex); return; }
        if (path.equals("/api/logout") && post) { system.logout(token(ex)); json(ex, 200, "{\"message\":\"Logged out.\"}"); return; }

        User user = system.requireUser(token(ex));        // everything below needs a login

        if (path.equals("/api/me") && get) { me(ex, user); return; }
        if (path.equals("/api/dashboard") && get) { dashboard(ex, user); return; }
        if (path.equals("/api/lost") && post) { submit(ex, user, true); return; }
        if (path.equals("/api/found") && post) { submit(ex, user, false); return; }
        if (path.equals("/api/upload") && post) { upload(ex, user); return; }
        if (path.equals("/api/reports/mine") && get) { myReports(ex, user); return; }
        if (path.equals("/api/reports/all") && get) { allReports(ex, user); return; }
        if (path.equals("/api/reports/status") && post) { updateMyStatus(ex, user); return; }
        if (path.equals("/api/reports/delete") && post) { deleteReport(ex, user); return; }
        if (path.equals("/api/matches") && get) { listMatches(ex, user); return; }
        if (path.equals("/api/matches/run") && post) { runMatching(ex, user); return; }
        if (path.equals("/api/matches/review") && post) { reviewMatch(ex, user); return; }
        if (path.equals("/api/admin/stats") && get) { adminStats(ex, user); return; }
        if (path.equals("/api/admin/reports") && get) { adminReports(ex, user); return; }
        if (path.equals("/api/admin/status") && post) { adminStatus(ex, user); return; }

        error(ex, 404, new Exception("Unknown request: " + path));
    }

    // =============================================================== handlers

    private static void register(HttpExchange ex) throws Exception {
        FormData f = form(ex);
        system.registerStudent(f.get("name"), f.get("studentID"), f.get("email"),
                f.get("phone"), f.get("password"), f.get("confirmPassword"));
        json(ex, 201, "{\"message\":\"Account created. You can now sign in.\"}");
    }

    private static void login(HttpExchange ex) throws Exception {
        FormData f = form(ex);
        Session s = system.login(f.get("email"), f.get("password"));
        User u = system.requireUser(s.getToken());
        json(ex, 200, "{" + Json.str("token", s.getToken()) + "," + Json.str("role", u.getRole()) + ","
                + Json.str("name", u.getName()) + "," + Json.str("home", u.getHomePage()) + "}");
    }

    private static void me(HttpExchange ex, User u) throws Exception {
        json(ex, 200, "{" + Json.str("name", u.getName()) + "," + Json.str("role", u.getRole()) + ","
                + Json.str("studentID", u.getStudentID()) + "," + Json.str("home", u.getHomePage()) + "}");
    }

    private static void dashboard(HttpExchange ex, User user) throws Exception {
        system.requireStudent(user);
        synchronized (system) {
            ItemReport[] mine = system.reportsFor(user);
            int lost = 0, found = 0;
            for (int i = 0; i < mine.length; i++) {
                if (mine[i].getType().equals("Lost")) lost++; else found++;
            }
            StringBuilder recent = new StringBuilder();
            for (int i = 0; i < mine.length && i < 5; i++) {
                if (i > 0) recent.append(",");
                recent.append(reportJson(mine[i], false));
            }
            json(ex, 200, "{\"lost\":" + lost + ",\"found\":" + found + ",\"matches\":"
                    + system.matchesFor(user).length + ",\"recent\":[" + recent + "]}");
        }
    }

    private static void submit(HttpExchange ex, User user, boolean isLost) throws Exception {
        FormData f = form(ex);
        ItemReport report;
        if (isLost) {
            report = system.submitLost(user, f.get("itemName"), f.get("category"),
                    f.get("description"), f.get("location"), f.get("date"));
        } else {
            report = system.submitFound(user, f.get("itemName"), f.get("category"),
                    f.get("description"), f.get("location"), f.get("date"));
        }
        // The report is already saved. Matching runs in the background so a slow or
        // unavailable AI service can never stop a report from being submitted.
        final String id = report.getItemID();
        new Thread(() -> system.runMatchingFor(id)).start();
        json(ex, 201, "{" + Json.str("id", id) + ",\"message\":\"Report submitted. Possible matches will appear under AI Matches.\"}");
    }

    private static void upload(HttpExchange ex, User user) throws Exception {
        String id = new FormData(ex.getRequestURI().getRawQuery()).get("id");
        byte[] data = ex.getRequestBody().readNBytes(FindItSystem.MAX_IMAGE_BYTES + 1);
        system.attachImage(user, id, data, ex.getRequestHeaders().getFirst("Content-Type"));
        json(ex, 200, "{\"message\":\"Image uploaded.\"}");
    }

    private static void myReports(HttpExchange ex, User user) throws Exception {
        synchronized (system) {
            ItemReport[] mine = system.reportsFor(user);
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < mine.length; i++) {
                if (i > 0) sb.append(",");
                sb.append(reportJson(mine[i], false));
            }
            json(ex, 200, sb.append("]").toString());
        }
    }

    /** Every report on campus. Reporter names and contact numbers are never included. */
    private static void allReports(HttpExchange ex, User user) throws Exception {
        synchronized (system) {
            ItemReport[] all = system.browseAll();
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < all.length; i++) {
                if (i > 0) sb.append(",");
                String s = reportJson(all[i], false);
                boolean mine = all[i].getUserID().equals(user.getUserID());
                sb.append(s, 0, s.length() - 1).append(",\"mine\":").append(mine).append("}");
            }
            json(ex, 200, sb.append("]").toString());
        }
    }

    private static void updateMyStatus(HttpExchange ex, User user) throws Exception {
        FormData f = form(ex);
        system.updateOwnStatus(user, f.get("id"), f.get("status"));
        json(ex, 200, "{\"message\":\"Report updated.\"}");
    }

    private static void deleteReport(HttpExchange ex, User user) throws Exception {
        system.deleteReport(user, form(ex).get("id"));
        json(ex, 200, "{\"message\":\"Report deleted.\"}");
    }

    private static void listMatches(HttpExchange ex, User user) throws Exception {
        synchronized (system) {
            Match[] list = system.matchesFor(user);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < list.length; i++) {
                if (i > 0) sb.append(",");
                sb.append(matchJson(list[i], user));
            }
            json(ex, 200, "{" + Json.str("aiMode", system.getMatcher().describeMode()) + ","
                    + Json.str("role", user.getRole()) + ",\"matches\":[" + sb + "]}");
        }
    }

    private static void runMatching(HttpExchange ex, User user) throws Exception {
        int added = system.runMatchingForUser(user);
        json(ex, 200, "{\"added\":" + added + ",\"message\":\"" + (added == 0
                ? "No new possible matches found."
                : added + " new possible match" + (added == 1 ? "" : "es") + " found.") + "\"}");
    }

    private static void reviewMatch(HttpExchange ex, User user) throws Exception {
        FormData f = form(ex);
        system.reviewMatch(user, f.get("id"), f.get("decision"));
        json(ex, 200, "{\"message\":\"Match " + (f.get("decision").equals("approve") ? "approved" : "rejected") + ".\"}");
    }

    private static void adminStats(HttpExchange ex, User user) throws Exception {
        system.requireAdmin(user);
        synchronized (system) {
            ItemReport[] all = system.reportsFor(user);
            int lost = 0, found = 0, pending = 0;
            for (int i = 0; i < all.length; i++) {
                if (all[i].getType().equals("Lost")) lost++; else found++;
                if (all[i].getStatus().equals("Pending")) pending++;
            }
            json(ex, 200, "{\"students\":" + system.countStudents() + ",\"lost\":" + lost + ",\"found\":" + found
                    + ",\"pending\":" + pending + ",\"matchesToReview\":" + system.countPendingMatches() + "}");
        }
    }

    private static void adminReports(HttpExchange ex, User user) throws Exception {
        system.requireAdmin(user);
        synchronized (system) {
            ItemReport[] all = system.reportsFor(user);
            StringBuilder sb = new StringBuilder("[");
            for (int i = 0; i < all.length; i++) {
                if (i > 0) sb.append(",");
                sb.append(reportJson(all[i], true));
            }
            json(ex, 200, sb.append("]").toString());
        }
    }

    private static void adminStatus(HttpExchange ex, User user) throws Exception {
        FormData f = form(ex);
        system.updateStatus(user, f.get("id"), f.get("status"));
        json(ex, 200, "{\"message\":\"Status updated.\"}");
    }

    // ============================================================ JSON output

    private static String reportJson(ItemReport r, boolean withOwner) {
        String s = "{" + Json.str("id", r.getItemID()) + "," + Json.str("type", r.getType()) + ","
                + Json.str("itemName", r.getItemName()) + "," + Json.str("category", r.getCategory()) + ","
                + Json.str("description", r.getDescription()) + "," + Json.str("location", r.getLocation()) + ","
                + Json.str("date", r.getDate()) + "," + Json.str("status", r.getStatus()) + ","
                + Json.str("imageUrl", r.hasImage() ? "/uploads/" + r.getImageFile() : "");
        if (withOwner) {
            User owner = system.findUserByID(r.getUserID());
            s += "," + Json.str("student", owner == null ? "(deleted)" : owner.getName())
                    + "," + Json.str("studentID", owner == null ? "" : owner.getStudentID())
                    + "," + Json.str("phone", owner == null ? "" : owner.getPhone());
        }
        return s + "}";
    }

    private static String matchJson(Match m, User viewer) {
        try {
            ItemReport lost = system.findReport(m.getLostID());
            ItemReport found = system.findReport(m.getFoundID());
            String yourRole = "";
            if (lost.getUserID().equals(viewer.getUserID())) yourRole = "lost";
            else if (found.getUserID().equals(viewer.getUserID())) yourRole = "found";
            String s = "{" + Json.str("id", m.getMatchID()) + ",\"score\":" + m.getScore() + ","
                    + Json.str("method", m.getMethod()) + "," + Json.str("reason", m.getExplanation()) + ","
                    + Json.str("status", m.getStatus()) + "," + Json.str("yourRole", yourRole) + ","
                    + Json.str("lostID", lost.getItemID()) + "," + Json.str("lostItem", lost.getItemName()) + ","
                    + Json.str("lostCategory", lost.getCategory()) + ","
                    + Json.str("lostLocation", lost.getLocation()) + "," + Json.str("lostDate", lost.getDate()) + ","
                    + Json.str("foundID", found.getItemID()) + "," + Json.str("foundItem", found.getItemName()) + ","
                    + Json.str("foundCategory", found.getCategory()) + ","
                    + Json.str("foundLocation", found.getLocation()) + "," + Json.str("foundDate", found.getDate());
            User lu = system.findUserByID(lost.getUserID());
            User fu = system.findUserByID(found.getUserID());
            boolean contactVisible = !viewer.canViewAllReports() && !yourRole.isEmpty()
                    && !m.getStatus().equals("Rejected")
                    && (m.getStatus().equals("Approved") || m.isRevealedTo(yourRole));
            s += "," + "\"contactVisible\":" + contactVisible;
            if (contactVisible) {
                // Shown after the student ran the AI check themselves (or an admin approved the match)
                User other = yourRole.equals("lost") ? fu : lu;
                s += "," + Json.str("otherName", other == null ? "" : other.getName())
                        + "," + Json.str("otherPhone", other == null ? "" : other.getPhone());
            }
            if (viewer.canViewAllReports()) {      // only admins see who reported and the full descriptions
                s += "," + Json.str("lostStudent", lu == null ? "" : lu.getName())
                        + "," + Json.str("lostPhone", lu == null ? "" : lu.getPhone())
                        + "," + Json.str("foundPhone", fu == null ? "" : fu.getPhone())
                        + "," + Json.str("foundStudent", fu == null ? "" : fu.getName())
                        + "," + Json.str("lostDescription", lost.getDescription())
                        + "," + Json.str("foundDescription", found.getDescription());
            }
            return s + "}";
        } catch (ReportNotFoundException e) {
            return "{" + Json.str("id", m.getMatchID()) + ",\"score\":0,\"status\":\"Rejected\"}";
        }
    }

    // ================================================================ helpers

    private static String token(HttpExchange ex) {
        return ex.getRequestHeaders().getFirst("X-Auth-Token");
    }

    private static FormData form(HttpExchange ex) throws Exception {
        byte[] body = ex.getRequestBody().readNBytes(100000);
        return new FormData(new String(body, StandardCharsets.UTF_8));
    }

    private static void addCors(HttpExchange ex) {
        ex.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        ex.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type, X-Auth-Token");
        ex.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, POST, OPTIONS");
    }

    private static void error(HttpExchange ex, int status, Exception e) throws Exception {
        json(ex, status, "{" + Json.str("error", e.getMessage()) + "}");
    }

    private static void json(HttpExchange ex, int status, String body) throws Exception {
        send(ex, status, "application/json; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange ex, int status, String type, byte[] bytes) throws Exception {
        ex.getResponseHeaders().add("Content-Type", type);
        ex.getResponseHeaders().add("Cache-Control", "no-store");
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream out = ex.getResponseBody()) {
            out.write(bytes);
        }
    }

    // ============================================================ static files

    private static void serveFile(HttpExchange ex, String path) throws Exception {
        if (path.equals("/")) path = "/login.html";
        File file;
        if (path.startsWith("/uploads/")) {
            String name = path.substring("/uploads/".length());
            file = name.matches("[A-Za-z0-9._-]+") && !name.contains("..")
                    ? new File(system.getUploadsDir(), name) : null;
        } else {
            file = (path.contains("..") || path.contains("\\")) ? null
                    : new File(frontendDir, path.substring(1));
        }
        if (file == null || !file.isFile()) {
            send(ex, 404, "text/plain; charset=utf-8", "Page not found.".getBytes(StandardCharsets.UTF_8));
            return;
        }
        send(ex, 200, contentType(file.getName()), Files.readAllBytes(file.toPath()));
    }

    private static String contentType(String name) {
        String n = name.toLowerCase();
        if (n.endsWith(".html")) return "text/html; charset=utf-8";
        if (n.endsWith(".css")) return "text/css; charset=utf-8";
        if (n.endsWith(".js")) return "text/javascript; charset=utf-8";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".gif")) return "image/gif";
        if (n.endsWith(".webp")) return "image/webp";
        return "application/octet-stream";
    }
}

import java.io.File;
import java.io.PrintWriter;
import java.util.Scanner;

/**
 * Loads and saves every record to plain text files (one record per line, fields
 * separated by "|"). Loading fills the arrays that FindItSystem owns and returns
 * how many records were loaded, which becomes that array's counter.
 */
public class FileManager {
    private final File dataDir;

    public FileManager(File dataDir) {
        this.dataDir = dataDir;
        if (!dataDir.exists()) dataDir.mkdirs();
    }

    public File getDataDir() { return dataDir; }

    private File file(String name) { return new File(dataDir, name); }

    // --------------------------------------------------------------- users
    public int loadUsers(User[] users) {
        int count = 0;
        File f = file("users.txt");
        if (!f.exists()) return 0;
        try (Scanner in = new Scanner(f, "UTF-8")) {
            int lineNo = 0;
            while (in.hasNextLine()) {
                String line = in.nextLine();
                lineNo++;
                if (line.trim().isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                if (p.length == 7) {   // older file without a phone column: add an empty phone
                    p = new String[] {p[0], p[1], p[2], p[3], p[4], "-", p[5], p[6]};
                }
                if (p.length != 8 || count >= users.length) {
                    System.out.println("users.txt line " + lineNo + " skipped (invalid)");
                    continue;
                }
                if (p[0].equals("ADMIN")) {
                    users[count++] = new Admin(p[1], p[2], p[3], p[4], p[5], p[6], p[7]);
                } else if (p[0].equals("STUDENT")) {
                    users[count++] = new Student(p[1], p[2], p[3], p[4], p[5], p[6], p[7]);
                } else {
                    System.out.println("users.txt line " + lineNo + " skipped (unknown role)");
                }
            }
        } catch (Exception e) {
            System.out.println("Could not read users.txt: " + e.getMessage());
        }
        return count;
    }

    public void saveUsers(User[] users, int count) {
        try (PrintWriter out = new PrintWriter(file("users.txt"), "UTF-8")) {
            for (int i = 0; i < count; i++) out.println(users[i].toFileString());
        } catch (Exception e) {
            System.out.println("Could not save users.txt: " + e.getMessage());
        }
    }

    // ------------------------------------------------------------- reports
    public int loadLostItems(LostItem[] items) {
        return loadReports("lostItems.txt", items, null);
    }

    public int loadFoundItems(FoundItem[] items) {
        return loadReports("foundItems.txt", null, items);
    }

    private int loadReports(String fileName, LostItem[] lost, FoundItem[] found) {
        int count = 0;
        File f = file(fileName);
        if (!f.exists()) return 0;
        int capacity = (lost != null) ? lost.length : found.length;
        try (Scanner in = new Scanner(f, "UTF-8")) {
            int lineNo = 0;
            while (in.hasNextLine()) {
                String line = in.nextLine();
                lineNo++;
                if (line.trim().isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                long created;
                try {
                    created = Long.parseLong(p[9]);
                } catch (Exception e) {
                    created = 0;
                }
                if (p.length != 10 || count >= capacity) {
                    System.out.println(fileName + " line " + lineNo + " skipped (invalid)");
                    continue;
                }
                if (lost != null) {
                    lost[count++] = new LostItem(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8], created);
                } else {
                    found[count++] = new FoundItem(p[0], p[1], p[2], p[3], p[4], p[5], p[6], p[7], p[8], created);
                }
            }
        } catch (Exception e) {
            System.out.println("Could not read " + fileName + ": " + e.getMessage());
        }
        return count;
    }

    public void saveLostItems(LostItem[] items, int count) {
        saveReports("lostItems.txt", items, count);
    }

    public void saveFoundItems(FoundItem[] items, int count) {
        saveReports("foundItems.txt", items, count);
    }

    private void saveReports(String fileName, ItemReport[] items, int count) {
        try (PrintWriter out = new PrintWriter(file(fileName), "UTF-8")) {
            for (int i = 0; i < count; i++) out.println(items[i].toFileString());
        } catch (Exception e) {
            System.out.println("Could not save " + fileName + ": " + e.getMessage());
        }
    }

    // ------------------------------------------------------------- matches
    public int loadMatches(Match[] matches) {
        int count = 0;
        File f = file("matches.txt");
        if (!f.exists()) return 0;
        try (Scanner in = new Scanner(f, "UTF-8")) {
            int lineNo = 0;
            while (in.hasNextLine()) {
                String line = in.nextLine();
                lineNo++;
                if (line.trim().isEmpty()) continue;
                String[] p = line.split("\\|", -1);
                int score;
                try {
                    score = Integer.parseInt(p[3]);
                } catch (Exception e) {
                    score = -1;
                }
                if ((p.length != 7 && p.length != 9) || score < 0 || count >= matches.length) {
                    System.out.println("matches.txt line " + lineNo + " skipped (invalid)");
                    continue;
                }
                boolean lostSeen = p.length == 9 && p[7].equals("true");   // older 7-field files: not revealed
                boolean foundSeen = p.length == 9 && p[8].equals("true");
                matches[count++] = new Match(p[0], p[1], p[2], score, p[4], p[5], p[6], lostSeen, foundSeen);
            }
        } catch (Exception e) {
            System.out.println("Could not read matches.txt: " + e.getMessage());
        }
        return count;
    }

    public void saveMatches(Match[] matches, int count) {
        try (PrintWriter out = new PrintWriter(file("matches.txt"), "UTF-8")) {
            for (int i = 0; i < count; i++) out.println(matches[i].toFileString());
        } catch (Exception e) {
            System.out.println("Could not save matches.txt: " + e.getMessage());
        }
    }
}

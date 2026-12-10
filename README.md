# FindIt Campus - Campus Lost & Found (Track 2: Campus Life & Student Services)

Java backend (plain arrays + counters, no Collections) with an HTML/CSS/JavaScript frontend.
The Java server serves the web pages and answers every request the pages make.

## Open and run in VS Code (recommended)
1. Install the **Extension Pack for Java** (VS Code will suggest it) and a JDK 11+.
2. **File > Open Folder** and choose the `campus-services` folder (the one that contains `backend` and `frontend`).
3. Press **F5** (or Run > Start Debugging). Wait for "FindIt Campus is running" in the terminal.
4. Open **http://localhost:8080** in your browser. You do not need Live Server.
5. Stop the server with the red square in the debug toolbar.
Alternative: Terminal > Run Task > "Run FindIt Campus".

## How to run without VS Code
1. Install JDK 11 or newer (check with `javac -version`).
2. Windows: double-click `run.bat`. macOS/Linux: run `./run.sh`.
   (Or compile yourself: `javac -d out backend/*.java` then `java -cp out Server`.
   Always start it from this folder, or from `backend/`.)
3. Open **http://localhost:8080** in your browser.

If port 8080 is busy, set the `PORT` environment variable and also change the
number in `frontend/api.js`.

## Accounts
- Admin (created automatically on first start): `admin@findit.com` / `Admin123!`
- Students: use "Create an account" on the login page.

## Optional: live AI matching
Matching works without any setup using a rule-based score (labelled "Rule-based"
on screen). To use a live AI model, set your key before running:
- Windows: `set ILMU_API_KEY=your-key`
- macOS/Linux: `export ILMU_API_KEY=your-key`
Optional: `FINDIT_AI_MODEL` changes the model (default `ilmu-glm-5.3-flash`).
Never put the key inside the project files you submit.
If the AI cannot be reached or answers badly, the rule-based result is used.

## Features
- **Contact number:** every student enters one when registering. A student sees the *other* student's
  contact number on the AI Matches page **after they themselves click "Check for new matches"** (the AI check).
  The automatic check that runs in the background when a report is submitted does not reveal anything, rejected
  matches never reveal anything, and an approved match also shows it. Admins always see it. It is never shown on
  the All Reports page. The reveal is stored per student in `matches.txt`, so it survives a restart.
- **All Reports:** any logged-in student can browse and search every lost and found report on campus.
- **Mark as found:** on My Reports, a student can set their own report to *Found it* / *Returned to owner*
  (Resolved) or back to *Still missing* / *Still holding* (Pending). Matched reports can only be closed,
  and a student cannot mark a report Matched; only an admin approving a match does that.

## Folders
- `backend/`  Java source (User/Student/Admin, ItemReport/LostItem/FoundItem, Match,
  MatchingService, FileManager, FindItSystem, Server, custom exceptions)
- `frontend/` HTML, CSS and JavaScript pages (`api.js` is the shared link to the backend)
- `data/`     text files written by the program (users, lostItems, foundItems, matches)
  and `data/uploads/` for item images

## Where each requirement is met
| Requirement | Where |
|---|---|
| Java backend | `backend/*.java` |
| GUI connected to backend | `frontend/*.html` + `api.js` call `/api/...` on `Server.java` |
| Plain arrays + counters | `FindItSystem.java` (`users/userCount`, `lostItems/lostCount`, `foundItems/foundCount`, `matches/matchCount`, `sessions/sessionCount`) |
| Inheritance + polymorphism | `User` -> `Student`/`Admin` (`getRole`, `canViewAllReports`, `getHomePage`); `ItemReport` -> `LostItem`/`FoundItem` (`getType`, `displayDetails`) |
| Custom exceptions | `InvalidLoginException`, `InvalidRegistrationException`, `DuplicateUserException`, `InvalidItemReportException`, `ArrayFullException`, `ReportNotFoundException`, `MatchNotFoundException`, `UnauthorizedAccessException`, `MatchingServiceException`; caught in `Server.handle` (and `MatchingService.compare`) |
| File I/O | `FileManager.java`; `FindItSystem.loadAll()` rebuilds the arrays at startup |
| AI feature | `MatchingService.java` (AI call + labelled rule-based fallback) |

## Text file formats (fields separated by `|`)
- `users.txt`: `ROLE|userID|studentID|name|email|phone|salt|passwordHash`
- `lostItems.txt` / `foundItems.txt`: `itemID|itemName|category|description|location|date|userID|status|imageFile|created`
- `matches.txt`: `matchID|lostID|foundID|score|method|explanation|status|lostRevealed|foundRevealed`
  (older 7-field lines still load; the two flags say whether each student has run the AI check)

// Students and admins can open this page, but they see different things
requireRole();

const session = getSession();
const isAdmin = session.role === "ADMIN";

const matchList = document.getElementById("matchList");
const matchMessage = document.getElementById("matchMessage");
const checkButton = document.getElementById("checkButton");

// Admins have a different menu
if (isAdmin) {
    document.querySelector(".nav-links").innerHTML =
        '<a href="admin.html">Dashboard</a>' +
        '<a href="matches.html" class="active">AI Matches</a>' +
        '<a href="login.html">Logout</a>';
    setupLogout();
    document.querySelector(".page-heading p").textContent =
        "Review the possible matches suggested by the matching system. Approving a match marks both reports as Matched.";
}

async function loadMatches() {
    try {
        const data = await api("/api/matches");
        document.getElementById("aiMode").textContent = "Current mode: " + data.aiMode;
        displayMatches(data.matches);
    } catch (error) {
        matchList.innerHTML = '<p class="empty-message">' + escapeHtml(error.message) + "</p>";
    }
}

function displayMatches(matches) {
    matchList.innerHTML = "";

    if (matches.length === 0) {
        matchList.innerHTML = '<p class="empty-message">No possible matches found yet.</p>';
        return;
    }

    for (let i = 0; i < matches.length; i++) {
        const match = matches[i];
        const card = document.createElement("div");
        card.className = "match-card";

        const lostLabel = match.yourRole === "lost" ? " (yours)" : "";
        const foundLabel = match.yourRole === "found" ? " (yours)" : "";

        // Admins also see who reported each item and the full descriptions
        const lostExtra = isAdmin
            ? "<p>Reported by: " + escapeHtml(match.lostStudent) + " (" + escapeHtml(match.lostPhone) + ")</p><p>Description: " + escapeHtml(match.lostDescription) + "</p>"
            : "";
        const foundExtra = isAdmin
            ? "<p>Reported by: " + escapeHtml(match.foundStudent) + " (" + escapeHtml(match.foundPhone) + ")</p><p>Description: " + escapeHtml(match.foundDescription) + "</p>"
            : "";

        let footer;
        if (isAdmin && match.status === "Suggested") {
            footer =
                '<div class="match-actions">' +
                '<button class="approve-button" data-id="' + escapeHtml(match.id) + '" data-decision="approve">Approve</button>' +
                '<button class="reject-button" data-id="' + escapeHtml(match.id) + '" data-decision="reject">Reject</button>' +
                "</div>";
        } else if (match.status === "Rejected") {
            footer = '<p class="match-note">Rejected by an admin.</p>';
        } else {
            // Students: the other student's contact number appears once they have run the AI check
            let contact = "";
            if (!isAdmin) {
                if (match.contactVisible && match.otherName) {
                    contact = '<p class="match-contact"><strong>Contact the other student:</strong> ' +
                        escapeHtml(match.otherName) + " &middot; " + escapeHtml(match.otherPhone) + "</p>";
                } else if (match.contactVisible) {
                    contact = '<p class="match-note">The other student\'s contact details are no longer available.</p>';
                } else {
                    contact = '<p class="match-note">Click "Check for new matches" to run the AI check and see the other student\'s contact number.</p>';
                }
            }
            footer = contact + (match.status === "Approved"
                ? '<p class="match-note">Approved by an admin. Please verify ownership before the item is handed over.</p>'
                : '<p class="match-note">Waiting for admin review. This is only a suggestion, not proof of ownership.</p>');
        }

        card.innerHTML =
            '<span class="match-score">' + match.score + "% Similarity</span>" +
            '<span class="method-pill">' + escapeHtml(match.method) + "</span>" +
            '<span class="status-pill ' + statusClass(match.status) + '">' + escapeHtml(match.status) + "</span>" +
            '<div class="item-details"><h3>Lost Item' + lostLabel + "</h3>" +
            "<p>Item: " + escapeHtml(match.lostItem) + "</p>" +
            "<p>Category: " + escapeHtml(match.lostCategory) + "</p>" +
            "<p>Location: " + escapeHtml(match.lostLocation) + "</p>" +
            "<p>Date: " + escapeHtml(match.lostDate) + "</p>" + lostExtra + "</div>" +
            '<div class="item-details"><h3>Found Item' + foundLabel + "</h3>" +
            "<p>Item: " + escapeHtml(match.foundItem) + "</p>" +
            "<p>Category: " + escapeHtml(match.foundCategory) + "</p>" +
            "<p>Location: " + escapeHtml(match.foundLocation) + "</p>" +
            "<p>Date: " + escapeHtml(match.foundDate) + "</p>" + foundExtra + "</div>" +
            '<div class="match-reason"><strong>Why this was suggested:</strong> ' + escapeHtml(match.reason) + "</div>" +
            footer;
        matchList.appendChild(card);
    }

    document.querySelectorAll(".approve-button, .reject-button").forEach(function (button) {
        button.addEventListener("click", async function () {
            try {
                const data = await api("/api/matches/review", {
                    method: "POST",
                    form: { id: this.dataset.id, decision: this.dataset.decision }
                });
                showMessage(matchMessage, data.message, true);
                loadMatches();
            } catch (error) {
                showMessage(matchMessage, error.message, false);
            }
        });
    });
}

// Ask the backend to check pending reports again (also useful if the AI was unavailable)
checkButton.addEventListener("click", async function () {
    checkButton.disabled = true;
    checkButton.textContent = "Checking...";
    try {
        const data = await api("/api/matches/run", { method: "POST" });
        showMessage(matchMessage, data.message, true);
        loadMatches();
    } catch (error) {
        showMessage(matchMessage, error.message, false);
    }
    checkButton.disabled = false;
    checkButton.textContent = "Check for new matches";
});

loadMatches();

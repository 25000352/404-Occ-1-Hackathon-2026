// Only logged-in students may open this page
if (requireRole("STUDENT")) {
    loadDashboard();
}

async function loadDashboard() {
    const session = getSession();
    document.querySelector(".welcome h1").textContent = "Welcome, " + session.name + "!";

    try {
        const data = await api("/api/dashboard");

        document.getElementById("lostCount").textContent = data.lost;
        document.getElementById("foundCount").textContent = data.found;
        document.getElementById("matchCount").textContent = data.matches;

        const list = document.getElementById("activityList");
        if (data.recent.length === 0) {
            list.innerHTML = '<p class="empty-message">No reports have been submitted yet.</p>';
            return;
        }

        list.innerHTML = "";
        for (let i = 0; i < data.recent.length; i++) {
            const report = data.recent[i];
            const item = document.createElement("div");
            item.className = "activity-item";
            item.innerHTML =
                "<h4>" + escapeHtml(report.itemName) + " (" + escapeHtml(report.type) + ")</h4>" +
                "<p>" + escapeHtml(report.id) + " &middot; " + escapeHtml(report.location) +
                " &middot; " + escapeHtml(report.date) + " &middot; " + escapeHtml(report.status) + "</p>";
            list.appendChild(item);
        }
    } catch (error) {
        document.getElementById("activityList").innerHTML =
            '<p class="empty-message">' + escapeHtml(error.message) + "</p>";
    }
}

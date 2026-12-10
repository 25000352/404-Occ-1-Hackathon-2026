// Only logged-in students may open this page
requireRole("STUDENT");

// Reports loaded from the Java backend
let reports = [];

// Get HTML elements
const reportTable = document.getElementById("reportTable");
const reportFilter = document.getElementById("reportFilter");
const emptyMessage = document.getElementById("emptyMessage");

// Load this student's reports from the backend
async function loadReports() {
    try {
        reports = await api("/api/reports/mine");
        displayReports();
    } catch (error) {
        emptyMessage.textContent = error.message;
    }
}

// Display reports
function displayReports() {
    reportTable.innerHTML = "";
    emptyMessage.textContent = "";

    const selectedType = reportFilter.value;
    let displayedCount = 0;

    for (let i = 0; i < reports.length; i++) {
        const report = reports[i];

        if (selectedType !== "All" && report.type !== selectedType) {
            continue;
        }
        displayedCount++;

        const imageCell = report.imageUrl
            ? '<a class="image-link" href="' + API_BASE + escapeHtml(report.imageUrl) + '" target="_blank">View</a>'
            : "-";

        // The owner can mark the report as found (Resolved) or still missing (Pending).
        // "Matched" is set by an admin approving a match, so it cannot be chosen here.
        const isLost = report.type === "Lost";
        let options = "";
        if (report.status === "Matched") {
            options += '<option value="Matched" selected>Matched</option>';
        } else {
            options += '<option value="Pending"' + (report.status === "Pending" ? " selected" : "") + ">" +
                (isLost ? "Still missing" : "Still holding") + "</option>";
        }
        options += '<option value="Resolved"' + (report.status === "Resolved" ? " selected" : "") + ">" +
            (isLost ? "Found it" : "Returned to owner") + "</option>";

        let actionCell = '<select class="status-select" data-id="' + escapeHtml(report.id) + '">' + options + "</select>";
        if (report.status === "Pending") {
            actionCell += ' <button class="delete-button" data-id="' + escapeHtml(report.id) + '">Delete</button>';
        }

        const row = document.createElement("tr");
        row.innerHTML =
            "<td>" + escapeHtml(report.id) + "</td>" +
            "<td>" + escapeHtml(report.itemName) + "</td>" +
            "<td>" + escapeHtml(report.type) + "</td>" +
            "<td>" + escapeHtml(report.date) + "</td>" +
            '<td><span class="status ' + statusClass(report.status) + '">' +
            escapeHtml(statusLabel(report.type, report.status)) + "</span></td>" +
            "<td>" + imageCell + "</td>" +
            "<td>" + actionCell + "</td>";
        reportTable.appendChild(row);
    }

    if (displayedCount === 0) {
        emptyMessage.textContent = "No reports found.";
    }

    document.querySelectorAll(".status-select").forEach(function (select) {
        select.addEventListener("change", async function () {
            try {
                await api("/api/reports/status", {
                    method: "POST",
                    form: { id: this.dataset.id, status: this.value }
                });
                loadReports();
            } catch (error) {
                emptyMessage.textContent = error.message;
                loadReports();
            }
        });
    });

    document.querySelectorAll(".delete-button").forEach(function (button) {
        button.addEventListener("click", async function () {
            if (!confirm("Delete report " + this.dataset.id + "?")) return;
            try {
                await api("/api/reports/delete", { method: "POST", form: { id: this.dataset.id } });
                loadReports();
            } catch (error) {
                emptyMessage.textContent = error.message;
            }
        });
    });
}

// Detect filter changes
reportFilter.addEventListener("change", displayReports);

// Load reports when page opens
loadReports();

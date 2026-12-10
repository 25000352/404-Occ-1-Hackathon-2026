// Only administrators may open this page (the Java backend also checks the role)
requireRole("ADMIN");

// Reports loaded from the Java backend
let reports = [];

// Get HTML elements
const reportTable = document.getElementById("adminReportTable");
const statusFilter = document.getElementById("statusFilter");
const emptyMessage = document.getElementById("emptyMessage");

// Load statistics from the backend
async function displayStatistics() {
    try {
        const stats = await api("/api/admin/stats");
        document.getElementById("studentCount").textContent = stats.students;
        document.getElementById("lostCount").textContent = stats.lost;
        document.getElementById("foundCount").textContent = stats.found;
        document.getElementById("pendingCount").textContent = stats.pending;
        document.getElementById("reviewCount").textContent = stats.matchesToReview;
    } catch (error) {
        emptyMessage.textContent = error.message;
    }
}

// Load all reports from the backend
async function loadReports() {
    try {
        reports = await api("/api/admin/reports");
        displayReports();
    } catch (error) {
        emptyMessage.textContent = error.message;
    }
}

// Display reports
function displayReports() {
    reportTable.innerHTML = "";
    emptyMessage.textContent = "";

    const selectedStatus = statusFilter.value;
    let displayedCount = 0;

    for (let i = 0; i < reports.length; i++) {
        const report = reports[i];

        if (selectedStatus !== "All" && report.status !== selectedStatus) {
            continue;
        }
        displayedCount++;

        const options = ["Pending", "Matched", "Resolved"].map(function (status) {
            return '<option value="' + status + '"' + (report.status === status ? " selected" : "") + ">" + status + "</option>";
        }).join("");

        const row = document.createElement("tr");
        row.innerHTML =
            "<td>" + escapeHtml(report.id) + "</td>" +
            "<td>" + escapeHtml(report.student) + " (" + escapeHtml(report.studentID) + ")<br><small>" + escapeHtml(report.phone) + "</small></td>" +
            "<td>" + escapeHtml(report.itemName) + "</td>" +
            "<td>" + escapeHtml(report.type) + "</td>" +
            '<td><span class="status ' + statusClass(report.status) + '">' + escapeHtml(report.status) + "</span></td>" +
            '<td><select class="action-select" data-id="' + escapeHtml(report.id) + '">' + options + "</select> " +
            '<button class="delete-button" data-id="' + escapeHtml(report.id) + '">Delete</button></td>';
        reportTable.appendChild(row);
    }

    if (displayedCount === 0) {
        emptyMessage.textContent = "No reports found.";
    }

    // Status dropdowns: the backend saves the change
    document.querySelectorAll(".action-select").forEach(function (select) {
        select.addEventListener("change", async function () {
            try {
                await api("/api/admin/status", {
                    method: "POST",
                    form: { id: this.dataset.id, status: this.value }
                });
                refreshAll();
            } catch (error) {
                emptyMessage.textContent = error.message;
            }
        });
    });

    // Delete buttons
    document.querySelectorAll(".delete-button").forEach(function (button) {
        button.addEventListener("click", async function () {
            if (!confirm("Delete report " + this.dataset.id + "?")) return;
            try {
                await api("/api/reports/delete", { method: "POST", form: { id: this.dataset.id } });
                refreshAll();
            } catch (error) {
                emptyMessage.textContent = error.message;
            }
        });
    });
}

function refreshAll() {
    displayStatistics();
    loadReports();
}

// Filter reports
statusFilter.addEventListener("change", displayReports);

// Initial display
refreshAll();

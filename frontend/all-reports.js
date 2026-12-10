// Any logged-in student may browse all reports
requireRole("STUDENT");

let reports = [];

const reportTable = document.getElementById("reportTable");
const reportFilter = document.getElementById("reportFilter");
const searchBox = document.getElementById("searchBox");
const emptyMessage = document.getElementById("emptyMessage");

async function loadReports() {
    try {
        reports = await api("/api/reports/all");
        displayReports();
    } catch (error) {
        emptyMessage.textContent = error.message;
    }
}

function displayReports() {
    reportTable.innerHTML = "";
    emptyMessage.textContent = "";

    const selectedType = reportFilter.value;
    const search = searchBox.value.trim().toLowerCase();
    let displayedCount = 0;

    for (let i = 0; i < reports.length; i++) {
        const report = reports[i];

        if (selectedType !== "All" && report.type !== selectedType) continue;

        const text = (report.itemName + " " + report.category + " " + report.location +
            " " + report.description).toLowerCase();
        if (search !== "" && !text.includes(search)) continue;

        displayedCount++;

        const imageCell = report.imageUrl
            ? '<a class="image-link" href="' + API_BASE + escapeHtml(report.imageUrl) + '" target="_blank">View</a>'
            : "-";
        const mineTag = report.mine ? '<span class="mine-tag">Yours</span>' : "";

        const row = document.createElement("tr");
        row.innerHTML =
            "<td>" + escapeHtml(report.id) + "</td>" +
            "<td>" + escapeHtml(report.itemName) + mineTag + "</td>" +
            "<td>" + escapeHtml(report.type) + "</td>" +
            "<td>" + escapeHtml(report.category) + "</td>" +
            "<td>" + escapeHtml(report.location) + "</td>" +
            "<td>" + escapeHtml(report.date) + "</td>" +
            '<td><span class="status ' + statusClass(report.status) + '">' +
            escapeHtml(statusLabel(report.type, report.status)) + "</span></td>" +
            "<td>" + imageCell + "</td>";
        reportTable.appendChild(row);
    }

    if (displayedCount === 0) {
        emptyMessage.textContent = "No reports found.";
    }
}

reportFilter.addEventListener("change", displayReports);
searchBox.addEventListener("input", displayReports);

loadReports();

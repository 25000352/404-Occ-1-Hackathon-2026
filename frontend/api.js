/*
 * api.js - shared by every page.
 * Sends requests to the Java backend and keeps the login session in the browser.
 * The browser only displays results: the Java backend decides what is allowed.
 *
 * If you open the pages through the Java server (http://localhost:8080) the
 * requests go to the same address. If you open them another way (for example
 * VS Code Live Server) they are sent to http://localhost:8080.
 * Using a different port? Change the number below.
 */
const API_BASE = (location.port === "8080") ? "" : "http://localhost:8080";

// ---------- Session (kept in the browser tab) ----------
function getSession() {
    return {
        token: sessionStorage.getItem("token"),
        role: sessionStorage.getItem("role"),
        name: sessionStorage.getItem("name")
    };
}

function saveSession(data) {
    sessionStorage.setItem("token", data.token);
    sessionStorage.setItem("role", data.role);
    sessionStorage.setItem("name", data.name);
}

function clearSession() {
    sessionStorage.removeItem("token");
    sessionStorage.removeItem("role");
    sessionStorage.removeItem("name");
}

// ---------- Calling the Java backend ----------
// options: { method: "POST", form: { field: value }, body: rawBody, headers: {} }
async function api(path, options) {
    options = options || {};
    const headers = options.headers || {};
    const session = getSession();
    if (session.token) headers["X-Auth-Token"] = session.token;

    let body;
    if (options.form) {
        body = new URLSearchParams(options.form).toString();
        headers["Content-Type"] = "application/x-www-form-urlencoded";
    } else if (options.body) {
        body = options.body;
    }

    let response;
    try {
        response = await fetch(API_BASE + path, {
            method: options.method || "GET",
            headers: headers,
            body: body
        });
    } catch (error) {
        throw new Error("Cannot reach the server. Start the Java backend and try again.");
    }

    let data = {};
    try {
        data = await response.json();
    } catch (error) {
        // the response had no JSON body
    }

    if (!response.ok) {
        // Session expired or backend restarted: go back to login
        if (response.status === 401 && session.token) {
            clearSession();
            window.location.href = "login.html";
        }
        throw new Error(data.error || "Something went wrong. Please try again.");
    }
    return data;
}

// ---------- Page protection ----------
// Pass "STUDENT", "ADMIN", or nothing (any logged-in user).
// Returns false and redirects if the visitor may not see this page.
function requireRole(role) {
    const session = getSession();
    if (!session.token) {
        window.location.href = "login.html";
        return false;
    }
    if (role && session.role !== role) {
        window.location.href = (session.role === "ADMIN") ? "admin.html" : "dashboard.html";
        return false;
    }
    return true;
}

// ---------- Logout links ----------
function setupLogout() {
    const links = document.querySelectorAll(".nav-links a[href='login.html']");
    links.forEach(function (link) {
        link.addEventListener("click", async function (event) {
            event.preventDefault();
            if (!confirm("Are you sure you want to logout?")) return;
            try {
                await api("/api/logout", { method: "POST" });
            } catch (error) {
                // log out in the browser even if the server cannot be reached
            }
            clearSession();
            window.location.href = "login.html";
        });
    });
}

// ---------- Small helpers ----------
function escapeHtml(text) {
    return String(text === undefined || text === null ? "" : text)
        .replace(/&/g, "&amp;")
        .replace(/</g, "&lt;")
        .replace(/>/g, "&gt;")
        .replace(/"/g, "&quot;")
        .replace(/'/g, "&#39;");
}

function showMessage(element, text, isSuccess) {
    element.textContent = text;
    element.style.color = isSuccess ? "green" : "red";
}

function statusClass(status) {
    return String(status).toLowerCase();
}

// Wording shown to students: a lost report that is Resolved means "Found",
// a found report that is Resolved means "Returned".
function statusLabel(type, status) {
    if (status === "Pending") return type === "Lost" ? "Still missing" : "Still holding";
    if (status === "Resolved") return type === "Lost" ? "Found" : "Returned";
    return status;
}

function todayString() {
    const now = new Date();
    const month = String(now.getMonth() + 1).padStart(2, "0");
    const day = String(now.getDate()).padStart(2, "0");
    return now.getFullYear() + "-" + month + "-" + day;
}

setupLogout();

// Get the login form and the message area
const loginForm = document.getElementById("loginForm");
const message = document.getElementById("message");

// Detect when the user submits the form
loginForm.addEventListener("submit", async function (event) {
    event.preventDefault();

    const email = document.getElementById("email").value.trim();
    const password = document.getElementById("password").value;

    if (email === "" || password === "") {
        showMessage(message, "Please fill in all fields.", false);
        return;
    }

    try {
        // The Java backend checks the account and tells us the role and home page
        const data = await api("/api/login", {
            method: "POST",
            form: { email: email, password: password }
        });
        saveSession(data);
        showMessage(message, "Login successful. Redirecting...", true);
        window.location.href = data.home;
    } catch (error) {
        showMessage(message, error.message, false);
    }
});

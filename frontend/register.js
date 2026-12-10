// Get the registration form and the message area
const registerForm = document.getElementById("registerForm");
const message = document.getElementById("message");

registerForm.addEventListener("submit", async function (event) {
    event.preventDefault();

    const name = document.getElementById("name").value.trim();
    const studentID = document.getElementById("studentID").value.trim();
    const email = document.getElementById("email").value.trim();
    const phone = document.getElementById("phone").value.trim();
    const password = document.getElementById("password").value;
    const confirmPassword = document.getElementById("confirmPassword").value;

    // Quick checks in the browser (the Java backend checks everything again)
    const digits = phone.replace(/[^0-9]/g, "");
    if (digits.length < 8 || digits.length > 15) {
        showMessage(message, "Enter a valid contact number (8-15 digits).", false);
        return;
    }
    if (password.length < 8) {
        showMessage(message, "Password must contain at least 8 characters.", false);
        return;
    }
    if (password !== confirmPassword) {
        showMessage(message, "Passwords do not match.", false);
        return;
    }

    try {
        const data = await api("/api/register", {
            method: "POST",
            form: {
                name: name,
                studentID: studentID,
                email: email,
                phone: phone,
                password: password,
                confirmPassword: confirmPassword
            }
        });
        showMessage(message, data.message, true);
        registerForm.reset();
        setTimeout(function () { window.location.href = "login.html"; }, 1500);
    } catch (error) {
        showMessage(message, error.message, false);
    }
});

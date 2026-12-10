// Only logged-in students may open this page
requireRole("STUDENT");

// Get the form and the message area
const foundForm = document.getElementById("foundForm");
const message = document.getElementById("message");
const dateInput = document.getElementById("dateFound");

// A date in the future is not allowed
dateInput.max = todayString();

// Handle form submission
foundForm.addEventListener("submit", async function (event) {
    event.preventDefault();

    const itemName = document.getElementById("itemName").value.trim();
    const category = document.getElementById("category").value;
    const location = document.getElementById("location").value.trim();
    const date = dateInput.value;
    const description = document.getElementById("description").value.trim();
    const itemImage = document.getElementById("itemImage").files[0];

    // Quick checks in the browser (the Java backend checks everything again)
    if (itemName === "" || category === "" || location === "" || date === "" || description === "") {
        showMessage(message, "Please complete all required fields.", false);
        return;
    }
    if (date > todayString()) {
        showMessage(message, "Date found cannot be in the future.", false);
        return;
    }
    if (itemImage && !itemImage.type.startsWith("image/")) {
        showMessage(message, "Please upload a valid image.", false);
        return;
    }
    if (itemImage && itemImage.size > 2 * 1024 * 1024) {
        showMessage(message, "Image must be 2 MB or smaller.", false);
        return;
    }

    try {
        // 1. Send the report to the Java backend
        const data = await api("/api/found", {
            method: "POST",
            form: {
                itemName: itemName,
                category: category,
                location: location,
                date: date,
                description: description
            }
        });

        // 2. Send the optional image for the report that was just created
        let text = data.message + " (Report ID: " + data.id + ")";
        if (itemImage) {
            try {
                await api("/api/upload?id=" + encodeURIComponent(data.id), {
                    method: "POST",
                    body: itemImage,
                    headers: { "Content-Type": itemImage.type }
                });
            } catch (uploadError) {
                text += " The image could not be uploaded: " + uploadError.message;
            }
        }

        showMessage(message, text, true);
        foundForm.reset();
    } catch (error) {
        showMessage(message, error.message, false);
    }
});

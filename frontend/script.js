const workspace = document.getElementById("workspace");
const toolTitle = document.getElementById("tool-title");
const toolDesc = document.getElementById("tool-desc");
const userInput = document.getElementById("user-input");
const aiOutput = document.getElementById("ai-output");
const buttons = document.querySelectorAll(".feature-card button");

buttons.forEach((btn) => {
    btn.addEventListener("click", () => {
        const card = btn.parentElement;
        const title = card.querySelector("h3").innerText;
        const desc = card.querySelector("p").innerText;

        toolTitle.innerText = title;
        toolDesc.innerText = desc;
        userInput.value = "";
        aiOutput.innerText = "Ready! Enter your input above and click Generate AI Response.";
        workspace.style.display = "block";
        workspace.scrollIntoView({ behavior: "smooth" });
    });
});

document.getElementById("generate-btn").addEventListener("click", async () => {
    const text = userInput.value.trim();
    if (!text) {
        aiOutput.innerText = "Please enter something first!";
        return;
    }

    aiOutput.innerText = "Thinking... Please wait.";

    try {
        const response = await fetch("http://localhost:8080/api/generate", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                tool: toolTitle.innerText,
                prompt: text
            })
        });

        const data = await response.json();
        aiOutput.innerText = data.reply;
    } catch (error) {
        aiOutput.innerText = "Could not connect to Java backend. Make sure BackendServer is running on port 8080!";
    }
});
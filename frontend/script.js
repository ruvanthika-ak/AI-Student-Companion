function getCurrentUser() {
    try {
        return JSON.parse(localStorage.getItem("studentUser")) || null;
    } catch {
        return null;
    }
}

const workspace = document.getElementById("workspace");
const toolTitle = document.getElementById("tool-title");
const toolDesc = document.getElementById("tool-desc");
const userInput = document.getElementById("user-input");
const aiOutput = document.getElementById("ai-output");
const historyList = document.getElementById("history-list");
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

    const user = getCurrentUser();
    const userId = user ? String(user.id) : "";

    try {
       const response = await fetch("https://ai-student-companion-api.onrender.com/api/generate", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
                tool: toolTitle.innerText,
                prompt: text,
                userId: userId
            })
        });

        const data = await response.json();
        aiOutput.innerText = data.reply;
        loadHistory();
        loadActivityHeatmap();
    } catch (error) {
        aiOutput.innerText = "Could not connect to Java backend. Make sure BackendServer is running.";
    }
});

async function loadHistory() {
    if (!historyList) return;
    const user = getCurrentUser();
    const query = user ? `?userId=${user.id}` : "";
    try {
        const response = await fetch(`https://ai-student-companion-api.onrender.com/api/history${query}`);
        const items = await response.json();

        if (!items.length) {
            historyList.innerHTML = '<p class="empty-history">No saved study sessions yet. Try any AI tool above!</p>';
            return;
        }

        historyList.innerHTML = items.map((item) => `
            <div class="history-card">
                <div class="history-meta">
                    <span class="history-tool">${escapeHtml(item.tool)}</span>
                    <span class="history-time">${escapeHtml(item.created_at)}</span>
                </div>
                <p class="history-prompt"><strong>Prompt:</strong> ${escapeHtml(item.prompt)}</p>
                <div class="history-reply">${escapeHtml(item.reply)}</div>
            </div>
        `).join("");
    } catch (error) {
        historyList.innerHTML = '<p class="empty-history">Start BackendServer to view saved MySQL history.</p>';
    }
}

function escapeHtml(str) {
    if (!str) return "";
    return str.replace(/&/g, "&amp;")
              .replace(/</g, "&lt;")
              .replace(/>/g, "&gt;");
}

const refreshBtn = document.getElementById("refresh-history-btn");
if (refreshBtn) {
    refreshBtn.addEventListener("click", loadHistory);
}

loadHistory();

async function loadActivityHeatmap() {
    const container = document.getElementById("activity-heatmap");
    const streakBadge = document.getElementById("streak-badge");
    if (!container) return;

    const user = getCurrentUser();
    const query = user ? `?userId=${user.id}` : "";

    let activityMap = {};
    try {
        const res = await fetch(`https://ai-student-companion-api.onrender.com/api/activity${query}`);
        const data = await res.json();
        data.forEach(item => {
            activityMap[item.date] = item.count;
        });
    } catch (err) {
        console.error("Failed to load activity:", err);
    }

    container.innerHTML = "";
    const today = new Date();
    const totalDays = 182;

    for (let i = totalDays - 1; i >= 0; i--) {
        const d = new Date(today);
        d.setDate(today.getDate() - i);
        const year = d.getFullYear();
        const month = String(d.getMonth() + 1).padStart(2, "0");
        const day = String(d.getDate()).padStart(2, "0");
        const dateStr = `${year}-${month}-${day}`;

        const count = activityMap[dateStr] || 0;
        let level = "level-0";
        if (count >= 7) level = "level-4";
        else if (count >= 4) level = "level-3";
        else if (count >= 2) level = "level-2";
        else if (count === 1) level = "level-1";

        const box = document.createElement("div");
        box.className = `heat-box ${level}`;
        box.title = `${count} study session${count === 1 ? "" : "s"} on ${dateStr}`;
        container.appendChild(box);
    }

    let streak = 0;
    const checkDate = new Date(today);
    while (true) {
        const y = checkDate.getFullYear();
        const m = String(checkDate.getMonth() + 1).padStart(2, "0");
        const dayStr = String(checkDate.getDate()).padStart(2, "0");
        const key = `${y}-${m}-${dayStr}`;

        if (activityMap[key] && activityMap[key] > 0) {
            streak++;
            checkDate.setDate(checkDate.getDate() - 1);
        } else {
            if (streak === 0 && checkDate.toDateString() === today.toDateString()) {
                checkDate.setDate(checkDate.getDate() - 1);
                continue;
            }
            break;
        }
    }

    if (streakBadge) {
        streakBadge.textContent = `${streak} day streak`;
    }
}

let authMode = "login";

function updateAuthUI() {
    const user = getCurrentUser();
    const authBox = document.getElementById("auth-box");
    const profileBar = document.getElementById("profile-bar");
    if (!authBox || !profileBar) return;

    if (user) {
        authBox.style.display = "none";
        profileBar.style.display = "flex";
        document.getElementById("profile-name").textContent = user.name;
        document.getElementById("profile-email").textContent = user.email;
        document.getElementById("profile-avatar").textContent = user.name.charAt(0).toUpperCase();
    } else {
        authBox.style.display = "block";
        profileBar.style.display = "none";
    }
}

document.addEventListener("DOMContentLoaded", () => {
    loadActivityHeatmap();

    const tabLogin = document.getElementById("tab-login");
    const tabSignup = document.getElementById("tab-signup");
    const nameInput = document.getElementById("auth-name");
    const submitBtn = document.getElementById("auth-submit-btn");
    const authForm = document.getElementById("auth-form");
    const authMsg = document.getElementById("auth-message");
    const logoutBtn = document.getElementById("logout-btn");

    if (tabLogin && tabSignup) {
        tabLogin.addEventListener("click", () => {
            authMode = "login";
            tabLogin.classList.add("active");
            tabSignup.classList.remove("active");
            nameInput.style.display = "none";
            nameInput.required = false;
            submitBtn.textContent = "Login";
            authMsg.textContent = "";
        });

        tabSignup.addEventListener("click", () => {
            authMode = "signup";
            tabSignup.classList.add("active");
            tabLogin.classList.remove("active");
            nameInput.style.display = "block";
            nameInput.required = true;
            submitBtn.textContent = "Create Account";
            authMsg.textContent = "";
        });
    }

    if (authForm) {
        authForm.addEventListener("submit", async (e) => {
            e.preventDefault();
            authMsg.textContent = "";
            const name = nameInput.value.trim();
            const email = document.getElementById("auth-email").value.trim();
            const password = document.getElementById("auth-password").value;

            const endpoint = authMode === "signup" ? "/api/signup" : "/api/login";
            const payload = authMode === "signup" ? { name, email, password } : { email, password };

            try {
const res = await fetch(`https://ai-student-companion-api.onrender.com${endpoint}`, {
                    method: "POST",
                    headers: { "Content-Type": "application/json" },
                    body: JSON.stringify(payload)
                });
                const data = await res.json();
                if (!res.ok) {
                    authMsg.textContent = data.error || "Authentication failed.";
                    return;
                }
                localStorage.setItem("studentUser", JSON.stringify(data));
                authForm.reset();
                updateAuthUI();
                loadHistory();
                loadActivityHeatmap();
            } catch (err) {
                authMsg.textContent = "Could not connect to Java backend.";
            }
        });
    }

    if (logoutBtn) {
        logoutBtn.addEventListener("click", () => {
            localStorage.removeItem("studentUser");
            updateAuthUI();
            loadHistory();
            loadActivityHeatmap();
        });
    }

    updateAuthUI();
});
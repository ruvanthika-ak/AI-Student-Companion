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
        loadHistory();
    } catch (error) {
        aiOutput.innerText = "Could not connect to Java backend. Make sure BackendServer is running on port 8080.";
    }
});

async function loadHistory() {
    if (!historyList) return;
    try {
        const response = await fetch("http://localhost:8080/api/history");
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

    let activityMap = {};
    try {
        const res = await fetch("http://localhost:8080/api/activity");
        const data = await res.json();
        data.forEach(item => {
            activityMap[item.date] = item.count;
        });
    } catch (err) {
        console.error("Failed to load activity:", err);
    }

    container.innerHTML = "";
    const today = new Date();
    const totalDays = 182; // 26 weeks (6 months)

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

    // Calculate current consecutive day streak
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
            // Allow streak to continue if today has 0 sessions yet but yesterday had activity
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

document.addEventListener("DOMContentLoaded", loadActivityHeatmap);
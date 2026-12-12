# AI Student Companion

A full-stack AI study assistant web application built to help students understand complex subjects, summarize lecture notes, practice Java interview questions, and track daily study consistency.

**Live Demo:** [ai-student-companion-5wwa.onrender.com](https://ai-student-companion-5wwa.onrender.com)  
*(Note: Hosted on Render's free tier—the initial request takes ~50 seconds to wake the backend container after inactivity.)*

## Key Features
- **Multi-Tool AI Study Suite:** Powered by the Google Gemini API for concept explanations (AI Doubt Solver), lecture note summarization, MCQ quiz generation, Java practice, and resume feedback.
- **User Authentication:** Student signup and login backed by persistent relational storage.
- **Learning History:** Automatically saves past prompts and AI responses per user for quick revision.
- **GitHub-Style Activity Heatmap:** Tracks daily study streaks and prompt activity visually.

## Tech Stack
- **Frontend:** HTML5, CSS3, Vanilla JavaScript (`fetch` REST integration)
- **Backend:** Java (`com.sun.net.httpserver.HttpServer`), JDBC
- **AI Integration:** Google Gemini API
- **Database:** TiDB Cloud (MySQL-compatible distributed SQL with SSL)
- **Deployment & DevOps:** Docker, Render (Web Service + Static Site), GitHub

## Project Structure
- `backend/BackendServer.java` – REST API endpoints, Gemini integration & JDBC queries
- `frontend/index.html` – Main UI & auth/tool sections
- `frontend/style.css` – Responsive styling & activity heatmap grid
- `frontend/script.js` – Frontend state, auth & API calls
- `Dockerfile` – Container build for Java backend deployment

## Environment Variables (Backend)
To run the backend locally or in cloud containers, configure:
- `GEMINI_API_KEY` – Google AI Studio API key
- `DB_URL` – JDBC connection string (`jdbc:mysql://<host>:4000/ai_student_companion?sslMode=VERIFY_IDENTITY`)
- `DB_USER` – Database username
- `DB_PASSWORD` – Database password

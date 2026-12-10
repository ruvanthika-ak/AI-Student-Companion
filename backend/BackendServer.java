package backend;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.Properties;

public class BackendServer {
    private static final Properties CONFIG = loadConfig();
    private static final String API_KEY = CONFIG.getProperty("GEMINI_API_KEY", "").trim();
    private static final String DB_URL = CONFIG.getProperty("DB_URL", "jdbc:mysql://localhost:3306/ai_student_companion").trim();
    private static final String DB_USER = CONFIG.getProperty("DB_USER", "root").trim();
    private static final String DB_PASSWORD = CONFIG.getProperty("DB_PASSWORD", "").trim();

    private static final String GEMINI_URL =
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=" + API_KEY;

    private static Properties loadConfig() {
        Properties prop = new Properties();
        try (InputStream input = new FileInputStream("backend/config.properties")) {
            prop.load(input);
            return prop;
        } catch (IOException e) {
            throw new RuntimeException("Missing backend/config.properties file!", e);
        }
    }

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/api/generate", BackendServer::handleGenerate);
        server.createContext("/api/history", BackendServer::handleHistory);
         server.createContext("/api/activity", new ActivityHandler());
        server.setExecutor(null);
        System.out.println("Java Backend running on http://localhost:8080");
        server.start();
    }
   

    private static void handleGenerate(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "POST, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        if (!"POST".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(405, -1);
            return;
        }

        String requestBody = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        String tool = extractJsonValue(requestBody, "tool");
        String userText = extractJsonValue(requestBody, "prompt");

        String fullPrompt = buildRolePrompt(tool, userText);
        String aiReply = callGemini(fullPrompt);

        saveToDatabase(tool, userText, aiReply);

        String jsonResponse = "{\"reply\":\"" + escapeJson(aiReply) + "\"}";
        byte[] responseBytes = jsonResponse.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, responseBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }

    private static void handleHistory(HttpExchange exchange) throws IOException {
        exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
        exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, OPTIONS");
        exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");

        if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
            exchange.sendResponseHeaders(204, -1);
            return;
        }

        StringBuilder jsonArray = new StringBuilder("[");
        String sql = "SELECT id, tool_name, user_prompt, ai_response, created_at FROM learning_history ORDER BY created_at DESC LIMIT 20";

        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
             PreparedStatement stmt = conn.prepareStatement(sql);
             ResultSet rs = stmt.executeQuery()) {

            boolean first = true;
            while (rs.next()) {
                if (!first) jsonArray.append(",");
                first = false;
                jsonArray.append("{")
                    .append("\"id\":").append(rs.getInt("id")).append(",")
                    .append("\"tool\":\"").append(escapeJson(rs.getString("tool_name"))).append("\",")
                    .append("\"prompt\":\"").append(escapeJson(rs.getString("user_prompt"))).append("\",")
                    .append("\"reply\":\"").append(escapeJson(rs.getString("ai_response"))).append("\",")
                    .append("\"created_at\":\"").append(escapeJson(rs.getString("created_at"))).append("\"")
                    .append("}");
            }
        } catch (SQLException e) {
            System.err.println("DB History Error: " + e.getMessage());
        }
        jsonArray.append("]");

        byte[] responseBytes = jsonArray.toString().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, responseBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }

    private static void saveToDatabase(String tool, String prompt, String reply) {
        String sql = "INSERT INTO learning_history (tool_name, user_prompt, ai_response) VALUES (?, ?, ?)";
        try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
             PreparedStatement stmt = conn.prepareStatement(sql)) {
            stmt.setString(1, tool);
            stmt.setString(2, prompt);
            stmt.setString(3, reply);
            stmt.executeUpdate();
            System.out.println("Saved to MySQL learning_history (" + tool + ")");
        } catch (SQLException e) {
            System.err.println("DB Save Error: " + e.getMessage());
        }
    }

    private static String buildRolePrompt(String tool, String input) {
        String rules = "Keep your answer concise (under 150 words, around 8-10 lines). Use plain text and simple bullet points without markdown stars or hashes.\n\n";
        if (tool.contains("Doubt")) {
            return rules + "Explain this engineering doubt simply with one short code example:\n\n" + input;
        } else if (tool.contains("Summarizer")) {
            return rules + "Summarize these notes into 5 short, exam-ready bullet points:\n\n" + input;
        } else if (tool.contains("Quiz")) {
            return rules + "Create 3 short multiple-choice questions with answers at the end on:\n\n" + input;
        } else if (tool.contains("Java")) {
            return rules + "Give a short Java solution with clean code and time complexity for:\n\n" + input;
        } else {
            return rules + "Give 4 crisp, actionable resume bullet improvements for:\n\n" + input;
        }
    }

    private static String callGemini(String prompt) {
        try {
            String payload = "{\"contents\":[{\"parts\":[{\"text\":\"" + escapeJson(prompt) + "\"}]}]}";

            HttpClient client = HttpClient.newHttpClient();
            HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create(GEMINI_URL))
                .header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(payload))
                .build();

            HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
            return extractGeminiText(response.body());
        } catch (Exception e) {
            return "Backend error: " + e.getMessage();
        }
    }
static class ActivityHandler implements HttpHandler {
     @Override
     public void handle(HttpExchange exchange) throws IOException {
         exchange.getResponseHeaders().add("Access-Control-Allow-Origin", "*");
         exchange.getResponseHeaders().add("Access-Control-Allow-Methods", "GET, OPTIONS");
         exchange.getResponseHeaders().add("Access-Control-Allow-Headers", "Content-Type");

         if ("OPTIONS".equalsIgnoreCase(exchange.getRequestMethod())) {
             exchange.sendResponseHeaders(204, -1);
             return;
         }

         String jsonResponse = fetchDailyActivity();
         byte[] responseBytes = jsonResponse.getBytes(StandardCharsets.UTF_8);
         exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
         exchange.sendResponseHeaders(200, responseBytes.length);
         try (OutputStream os = exchange.getResponseBody()) {
             os.write(responseBytes);
         }
     }
 }

 private static String fetchDailyActivity() {
     String sql = "SELECT DATE(created_at) AS study_date, COUNT(*) AS sessions " +
                  "FROM learning_history GROUP BY DATE(created_at) ORDER BY study_date ASC";
     StringBuilder json = new StringBuilder("[");
     try (Connection conn = DriverManager.getConnection(DB_URL, DB_USER, DB_PASSWORD);
          PreparedStatement stmt = conn.prepareStatement(sql);
          ResultSet rs = stmt.executeQuery()) {
         boolean first = true;
         while (rs.next()) {
             if (!first) json.append(",");
             first = false;
             json.append("{")
                 .append("\"date\":\"").append(escapeJson(rs.getString("study_date"))).append("\",")
                 .append("\"count\":").append(rs.getInt("sessions"))
                 .append("}");
         }
     } catch (SQLException e) {
         System.err.println("MySQL Activity Fetch Error: " + e.getMessage());
     }
     json.append("]");
     return json.toString();
 }
    private static String extractJsonValue(String json, String key) {
        String search = "\"" + key + "\":\"";
        int start = json.indexOf(search);
        if (start == -1) return "";
        start += search.length();
        StringBuilder sb = new StringBuilder();
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                char next = json.charAt(++i);
                if (next == 'n') sb.append('\n');
                else if (next == 'r') sb.append('\r');
                else if (next == 't') sb.append('\t');
                else sb.append(next);
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static String extractGeminiText(String json) {
     String marker = "\"text\": \"";
     int start = json.indexOf(marker);
     if (start == -1) {
         marker = "\"text\":\"";
         start = json.indexOf(marker);
     }
     if (start == -1) return "API Response: " + json;
     start += marker.length();
     StringBuilder sb = new StringBuilder();
     for (int i = start; i < json.length(); i++) {
         char c = json.charAt(i);
         if (c == '\\' && i + 1 < json.length()) {
             char next = json.charAt(++i);
             if (next == 'n') sb.append('\n');
             else if (next == 'r') sb.append('\r');
             else if (next == 't') sb.append('\t');
             else if (next == '"') sb.append('"');
             else if (next == '\\') sb.append('\\');
             else sb.append(next);
         } else if (c == '"') {
             break;
         } else {
             sb.append(c);
         }
     }
     return sb.toString();
 }

    private static String escapeJson(String text) {
        if (text == null) return "";
        return text.replace("\\", "\\\\")
                   .replace("\"", "\\\"")
                   .replace("\n", "\\n")
                   .replace("\r", "")
                   .replace("\t", "\\t");
    }
}
package backend;
import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.io.*;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Properties;

public class BackendServer {
   private static final String API_KEY = loadApiKey();
private static final String GEMINI_URL =
    "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=" + API_KEY;

private static String loadApiKey() {
    try (InputStream input = new FileInputStream("backend/config.properties")) {
        Properties prop = new Properties();
        prop.load(input);
        return prop.getProperty("GEMINI_API_KEY", "").trim();
    } catch (IOException e) {
        throw new RuntimeException("Missing backend/config.properties file!", e);
    }
}

    public static void main(String[] args) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress(8080), 0);
        server.createContext("/api/generate", BackendServer::handleGenerate);
        server.setExecutor(null);
        System.out.println("Java Backend running on http://localhost:8080");
        server.start();
    }

    private static void handleGenerate(HttpExchange exchange) throws IOException {
        // Allow requests from your local frontend (CORS headers)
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

        String jsonResponse = "{\"reply\":\"" + escapeJson(aiReply) + "\"}";
        byte[] responseBytes = jsonResponse.getBytes(StandardCharsets.UTF_8);

        exchange.getResponseHeaders().add("Content-Type", "application/json; charset=UTF-8");
        exchange.sendResponseHeaders(200, responseBytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(responseBytes);
        }
    }

   private static String buildRolePrompt(String tool, String input) {
    String rules = "Keep your answer concise (under 150 words, around 8-10 lines). Use plain text and simple bullet points only—do NOT use markdown symbols like ** or ###.\n\n";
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
        return text.replace("\\", "\\\\")
                   .replace("\"", "\\\"")
                   .replace("\n", "\\n")
                   .replace("\r", "")
                   .replace("\t", "\\t");
    }
}
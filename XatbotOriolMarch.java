import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Scanner;
 // Link Github: https://github.com/OriolMarch/PE_04_Xatbot_Definitiu_OriolMarch
public class XatbotOriolMarch {

    // Colors ANSI
    private static final String RESET = "\u001B[0m";
    private static final String NEGRETA = "\u001B[1m";
    private static final String USUARI = "\u001B[36m";   // cian
    private static final String BOT    = "\u001B[32m";   // verd
    private static final String ERR    = "\u001B[31m";   // vermell
    private static final String INFO   = "\u001B[35m";   // magenta
    private static final String SIST   = "\u001B[33m";   // groc (ABANS ESTAVA NULL!)

    // Config inicial
    private static String API_KEY = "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";
    private static String MODEL = "gpt-3.5-turbo";       
    private static double TEMPERATURA = 0.7;
    private static String ROL_SISTEMA = "Ets un assistent útil i respectuós. Respon en català amb claredat i exemples.";

    // Historial com a cadena JSON
    private static String historialJson = "{\"role\":\"system\",\"content\":" + escapeJson(ROL_SISTEMA) + "}";
    private static final int MAX_HIST_CHARS = 60_000;

    // Client HTTP
    private static final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .build();

    public static void main(String[] args) {
        capcalera();

        if (API_KEY == null || API_KEY.isBlank()) {
            out(ERR, "No hi ha clau d'API definida. Edita API_KEY al fitxer per proves locals.");
            return;
        }

        mostraEstat();

        Scanner sc = new Scanner(System.in);
        boolean seguir = true;

        while (seguir) {
            System.out.print(USUARI + NEGRETA + "Tu> " + RESET);
            String entrada = sc.nextLine();
            if (entrada == null || entrada.trim().isEmpty()) continue;

            if (entrada.startsWith("/")) {
                seguir = processarOrdre(entrada);
                continue;
            }

            afegeixUser(entrada);

            String resposta = cridarOpenAI();
            if (resposta == null) {
                out(ERR, "No s'ha pogut obtenir resposta del model.");
                continue;
            }

            afegeixAssistant(resposta);
            out(BOT, "Bot> " + resposta);
        }

        sc.close();
        out(INFO, "Sessió finalitzada.");
    }

    //  ORDRES 

    private static boolean processarOrdre(String in) {
        String low = in.toLowerCase();

        if (low.equals("/sortir")) return false;

        if (low.equals("/ajuda")) {
            out(SIST, "Ordres disponibles:");
            out(SIST, "/ajuda   -> mostra aquesta ajuda");
            out(SIST, "/model N -> canvia el model");
            out(SIST, "/rol T   -> canvia el rol del sistema");
            out(SIST, "/temp X  -> canvia la temperatura");
            out(SIST, "/neteja  -> esborra l'historial");
            out(SIST, "/estat   -> mostra la configuració actual");
            out(SIST, "/sortir  -> surt del programa");
            return true;
        }

        if (low.startsWith("/model")) {
            String[] parts = in.split("\\s+", 2);
            if (parts.length < 2) { out(ERR, "Ús: /model gpt-3.5-turbo"); return true; }
            MODEL = parts[1].trim();
            out(INFO, "Model actual: " + MODEL);
            return true;
        }

        if (low.startsWith("/rol")) {
            String[] parts = in.split("\\s+", 2);
            if (parts.length < 2) { out(ERR, "Ús: /rol text"); return true; }
            ROL_SISTEMA = parts[1].trim();
            historialJson = "{\"role\":\"system\",\"content\":" + escapeJson(ROL_SISTEMA) + "}";
            out(INFO, "Rol del sistema actualitzat.");
            return true;
        }

        if (low.startsWith("/temp")) {
            String[] parts = in.split("\\s+");
            if (parts.length != 2) { out(ERR, "Ús: /temp 0.0..2.0"); return true; }
            try {
                TEMPERATURA = Double.parseDouble(parts[1]);
                out(INFO, "Temperatura: " + TEMPERATURA);
            } catch (NumberFormatException e) {
                out(ERR, "Valor no vàlid.");
            }
            return true;
        }

        if (low.equals("/neteja")) {
            historialJson = "{\"role\":\"system\",\"content\":" + escapeJson(ROL_SISTEMA) + "}";
            out(INFO, "Historial esborrat.");
            return true;
        }

        if (low.equals("/estat")) {
            mostraEstat();
            return true;
        }

        out(ERR, "Ordre desconeguda. Escriu /ajuda.");
        return true;
    }

    private static void mostraEstat() {
        out(INFO, "Model: " + MODEL + " | Temperatura: " + TEMPERATURA);
        out(INFO, "Rol: " + ROL_SISTEMA);
        out(INFO, "Ordres: /ajuda /model /rol /temp /neteja /estat /sortir");
    }

    // ======== CRIDA A L’API ========

    private static String cridarOpenAI() {
        try {
            String body = "{"
                    + "\"model\":\"" + MODEL + "\","
                    + "\"temperature\":" + TEMPERATURA + ","
                    + "\"messages\":[" + historialJson + "]"
                    + "}";

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.openai.com/v1/chat/completions"))
                    .timeout(Duration.ofSeconds(45))
                    .header("Authorization", "Bearer " + API_KEY)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8))
                    .build();

            HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int code = resp.statusCode();

            if (code == 200) {
                String text = extreuContent(resp.body());
                return text;
            } else {
                out(ERR, "Error HTTP " + code + ": " + resp.body());
                return null;
            }

        } catch (java.io.IOException | InterruptedException e) {
            out(ERR, "Error de xarxa: " + e.getMessage());
            return null;
        } catch (Exception ex) {
            out(ERR, "Error inesperat: " + ex.getMessage());
            return null;
        }
    }

    //  HISTORIAL 

    private static void afegeixUser(String text) {
        historialJson += ",{\"role\":\"user\",\"content\":" + escapeJson(text) + "}";
        limitaTamanyHistorial();
    }

    private static void afegeixAssistant(String text) {
        historialJson += ",{\"role\":\"assistant\",\"content\":" + escapeJson(text) + "}";
        limitaTamanyHistorial();
    }

    private static void limitaTamanyHistorial() {
        if (historialJson.length() > MAX_HIST_CHARS) {
            int idx = historialJson.indexOf(",{\"role\":\"user\"");
            if (idx > 0) {
                historialJson = "{\"role\":\"system\",\"content\":" + escapeJson(ROL_SISTEMA) + "}"
                        + historialJson.substring(idx);
            }
        }
    }

    //  JSON 

    private static String escapeJson(String s) {
        StringBuilder sb = new StringBuilder("\"");
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"': sb.append("\\\""); break;
                case '\\': sb.append("\\\\"); break;
                case '\n': sb.append("\\n"); break;
                case '\r': sb.append("\\r"); break;
                case '\t': sb.append("\\t"); break;
                default: sb.append(c);
            }
        }
        sb.append("\"");
        return sb.toString();
    }

    private static String extreuContent(String json) {
        String marker = "\"content\":\"";
        int start = json.indexOf(marker);
        if (start < 0) return "(sense contingut)";
        start += marker.length();
        StringBuilder sb = new StringBuilder();
        boolean escapant = false;
        for (int i = start; i < json.length(); i++) {
            char c = json.charAt(i);
            if (escapant) {
                if (c == 'n') sb.append('\n');
                else sb.append(c);
                escapant = false;
            } else if (c == '\\') {
                escapant = true;
            } else if (c == '"') {
                break;
            } else {
                sb.append(c);
            }
        }
        return sb.toString();
    }

    private static void out(String color, String text) {
        System.out.println(color + text + RESET);
    }

    private static void capcalera() {
        System.out.println("Oriol March Vernet");
        System.out.println("XATBOT DE CONSOLA");
        
    }
}

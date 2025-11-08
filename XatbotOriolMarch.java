import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Scanner;


public class XatbotOriolMarch {

    //  Colors ANSI 
    private static final String RESET = "\u001B[0m";
    private static final String NEGRETA = "\u001B[1m";
    private static final String USUARI = "\u001B[36m";   // cian
    private static final String BOT    = "\u001B[32m";   // verd
    private static final String ERR    = "\u001B[31m";   // vermell
    private static final String INFO   = "\u001B[35m";   // magenta

    //  Config inicial

    private static String API_KEY = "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";
    private static String MODEL = "gpt-3.5-turbo";       
    private static double TEMPERATURA = 0.7;
    private static String ROL_SISTEMA = "Ets un assistent útil i respectuós. Respon en català amb claredat i exemples.";

    // “Historial” com a cadena JSON
    // Guardem el contingut de "messages" com text concatenat separat per comes.
    
    private static String historialJson = "{\"role\":\"system\",\"content\":" + escapeJson(ROL_SISTEMA) + "}";

    private static final int MAX_HIST_CHARS = 60_000;

    // Client HTTP
    private static final HttpClient client = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(30))
            .build();
    private static final String SIST = null;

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
            if (entrada == null) {
                continue;
            }
            entrada = entrada.trim();
            if (entrada.isEmpty()) {
                continue;
            }

            if (entrada.startsWith("/")) {
                seguir = processarOrdre(entrada);
                continue;
            }

            // Afegim missatge d'usuari a l’historial JSON
            afegeixUser(entrada);

            // Cridem al model amb tot el context
            String resposta = cridarOpenAI();
            if (resposta == null) {
                out(ERR, "No s'ha pogut obtenir resposta del model.");
                continue;
            }

            // Afegim resposta del model a l’historial
            afegeixAssistant(resposta);

            // Mostrem
            out(BOT, "Bot> " + resposta);
        }

        sc.close();
        out(INFO, "Sessió finalitzada.");
    }

    //  Ordres 

    private static boolean processarOrdre(String in) {
        String low = in.toLowerCase();

        if (low.equals("/sortir")) {
            return false;
        }

        if (low.equals("/ajuda")) {
            out(SIST, "Ordres disponibles:");
            out(SIST, "/ajuda               -> mostra aquesta ajuda");
            out(SIST, "/model NOM           -> canvia el model (gpt-4.1 | gpt-4o | gpt-4o-mini | gpt-3.5-turbo)");
            out(SIST, "/rol TEXT            -> canvia el rol del sistema");
            out(SIST, "/temp VALOR          -> canvia la temperatura (0.0..2.0)");
            out(SIST, "/neteja              -> esborra l'historial (manté la config actual)");
            out(SIST, "/estat               -> mostra model/rol/temperatura actuals");
            out(SIST, "/sortir              -> acaba la sessió");
            return true;
        }

        if (low.startsWith("/model")) {
            String[] parts = in.split("\\s+", 2);
            if (parts.length < 2) {
                out(ERR, "Ús: /model gpt-4.1 | gpt-4o | gpt-4o-mini | gpt-3.5-turbo");
                return true;
            }
            String nou = parts[1].trim();
            if (nou.isEmpty()) {
                out(ERR, "Introdueix un nom de model vàlid.");
                return true;
            }
            MODEL = nou;
            out(INFO, "Model actual: " + MODEL);
            return true;
        }

        if (low.startsWith("/rol")) {
            String[] parts = in.split("\\s+", 2);
            if (parts.length < 2) {
                out(ERR, "Ús: /rol Text del rol del sistema");
                return true;
            }
            String nouRol = parts[1].trim();
            if (nouRol.isEmpty()) {
                out(ERR, "El rol no pot ser buit.");
                return true;
            }
            ROL_SISTEMA = nouRol;
            // Reinicialitzem historial amb el nou system prompt
            historialJson = "{\"role\":\"system\",\"content\":" + escapeJson(ROL_SISTEMA) + "}";
            out(INFO, "Rol del sistema actualitzat i historial reiniciat.");
            return true;
        }

        if (low.startsWith("/temp")) {
            String[] parts = in.split("\\s+");
            if (parts.length != 2) {
                out(ERR, "Ús: /temp 0.0..2.0");
                return true;
            }
            try {
                double t = Double.parseDouble(parts[1]);
                if (t < 0.0) {
                    t = 0.0;
                }
                if (t > 2.0) {
                    t = 2.0;
                }
                TEMPERATURA = t;
                out(INFO, "Temperatura: " + TEMPERATURA);
            } catch (NumberFormatException e) {
                out(ERR, "Valor no numèric. Exemple: /temp 0.7");
            }
            return true;
        }

        if (low.equals("/neteja")) {
            historialJson = "{\"role\":\"system\",\"content\":" + escapeJson(ROL_SISTEMA) + "}";
            out(INFO, "Historial esborrat (es manté model/rol/temperatura).");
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

    // ====================== Crida a OpenAI ======================

    private static String cridarOpenAI() {
        try {
            // Cos JSON complet per /v1/chat/completions amb l’historial acumulat
            String body = "{"
                    + "\"model\":\"" + MODEL + "\","
                    + "\"temperature\":" + TEMPERATURA + ","
                    + "\"messages\":[" + historialJson + "]"
                    + "}";

            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://api.openai.com/v1/chat/completions"))
                    .timeout(Duration.ofSeconds(60))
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
                if (code == 401) {
                    out(ERR, "401 No autoritzat: clau d’API invàlida o faltant.");
                } else if (code == 403) {
                    out(ERR, "403 Prohibit: permisos insuficients per al model/endpoint.");
                } else if (code == 429) {
                    out(ERR, "429 Massa peticions: espera uns segons i torna-ho a provar.");
                } else if (code >= 500) {
                    out(ERR, "Error servidor OpenAI (" + code + ").");
                } else {
                    out(ERR, "Error HTTP (" + code + "): " + resp.body());
                }
                return null;
            }

        } catch (java.io.IOException | InterruptedException e) {
            out(ERR, "Error de xarxa/IO: " + e.getMessage());
            return null;
        } catch (Exception ex) {
            out(ERR, "Error inesperat: " + ex.getMessage());
            return null;
        }
    }

    // ====================== Historial (sense arrays) ======================

    private static void afegeixUser(String text) {
        historialJson = historialJson + ",{\"role\":\"user\",\"content\":" + escapeJson(text) + "}";
        limitaTamanyHistorial();
    }

    private static void afegeixAssistant(String text) {
        historialJson = historialJson + ",{\"role\":\"assistant\",\"content\":" + escapeJson(text) + "}";
        limitaTamanyHistorial();
    }

    // Tall simple si el JSON creix massa (eliminem el prefix fins al primer missatge d'usuari)
    private static void limitaTamanyHistorial() {
        if (historialJson.length() > MAX_HIST_CHARS) {
            int idx = historialJson.indexOf(",{\"role\":\"user\"");
            if (idx > 0) {
                historialJson = "{\"role\":\"system\",\"content\":" + escapeJson(ROL_SISTEMA) + "}"
                        + historialJson.substring(idx);
            }
        }
    }

    //  Utilitats JSON

    // Converteix text en una cadena JSON segura
    private static String escapeJson(String s) {
        String result = "\"";
        int i = 0;
        while (i < s.length()) {
            char c = s.charAt(i);
            if (c == '"') {
                result = result + "\\\"";
            } else if (c == '\\') {
                result = result + "\\\\";
            } else if (c == '\n') {
                result = result + "\\n";
            } else if (c == '\r') {
                result = result + "\\r";
            } else if (c == '\t') {
                result = result + "\\t";
            } else {
                result = result + c;
            }
            i = i + 1;
        }
        result = result + "\"";
        return result;
    }

    // Extreu choices[0].message.content del JSON   
    private static String extreuContent(String json) {
        String marker = "\"content\":\"";
        int start = json.indexOf(marker);
        if (start < 0) {
            return "(sense contingut)";
        }
        start = start + marker.length();

        String text = "";
        boolean escapant = false;

        int i = start;
        while (i < json.length()) {
            char c = json.charAt(i);
            if (escapant) {
                if (c == 'n') {
                    text = text + '\n';
                } else if (c == 'r') {
                    text = text + '\r';
                } else if (c == 't') {
                    text = text + '\t';
                } else if (c == '"') {
                    text = text + '"';
                } else if (c == '\\') {
                    text = text + '\\';
                } else {
                    text = text + c;
                }
                escapant = false;
            } else {
                if (c == '\\') {
                    escapant = true;
                } else if (c == '"') {
                    break;
                } else {
                    text = text + c;
                }
            }
            i = i + 1;
        }
        return text;
    }

    private static void out(String color, String text) {
        System.out.println(color + text + RESET);
    }

    private static void capcalera() {
        System.out.println("Oriol March Vernet - Xatbot");
        System.out.println();
    }
}

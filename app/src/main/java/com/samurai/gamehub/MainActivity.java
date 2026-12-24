package com.samurai.gamehub;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.InputMethodManager;
import android.content.Context;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends Activity {
    private static final int BG = Color.rgb(17, 20, 28);
    private static final int PANEL = Color.rgb(29, 34, 45);
    private static final int TEXT = Color.rgb(239, 241, 245);
    private static final int MUTED = Color.rgb(164, 173, 188);
    private static final int ACCENT = Color.rgb(186, 75, 69);
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private LinearLayout content;
    private EditText serverInput;
    private EditText searchInput;
    private String selectedAppId;

    @Override
    public void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setStatusBarColor(BG);
        getWindow().setNavigationBarColor(BG);

        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(18), dp(20), dp(28));
        content.setBackgroundColor(BG);
        scroll.addView(content);
        setContentView(scroll);

        TextView title = text("SAMURAI  /  GAME HUB", 13, ACCENT, true);
        title.setLetterSpacing(0.12f);
        content.addView(title);

        TextView hero = text("Sua biblioteca.\nSua tela. Seu jogo.", 29, TEXT, true);
        LinearLayout.LayoutParams heroParams = params(-1, -2);
        heroParams.topMargin = dp(12);
        content.addView(hero, heroParams);

        TextView intro = text(
                "Encontre jogos na Steam e na Epic, ou conecte-se a um PC host autorizado.",
                15, MUTED, false);
        LinearLayout.LayoutParams introParams = params(-1, -2);
        introParams.topMargin = dp(10);
        content.addView(intro, introParams);

        section("Perfil do desenvolvedor");
        TextView developerProfile = text(
                "Juan Antonio Sánchez Santamaría (JASS)\n"
                        + "Technical Project Lead @ Bertrandt\n"
                        + "Tutor Professor @ UNED\n\n"
                        + "Arquitetura limpa · IA no SDLC · Compiladores · Python · Java · C# · TypeScript",
                14, TEXT, false);
        developerProfile.setPadding(dp(14), dp(14), dp(14), dp(14));
        developerProfile.setBackground(panelBackground());
        content.addView(developerProfile);
        addLibraryGame(
                "Portfolio",
                "jassdev.tech",
                "Visitar",
                () -> openUrl("https://jassdev.tech"));
        addLibraryGame(
                "LinkedIn",
                "Juan Antonio Sánchez",
                "Conectar",
                () -> openUrl("https://www.linkedin.com/in/jasanchezsantamaria"));
        addLibraryGame(
                "GitHub",
                "juanan09",
                "Ver perfil",
                () -> openUrl("https://github.com/juanan09"));

        section("Grátis para jogar");
        TextView freeNote = text(
                "Fortnite é grátis e abre no Xbox Cloud Gaming. Requer internet estável, "
                        + "conta Microsoft e disponibilidade na região. Entre ou vincule "
                        + "sua conta Epic para acessar seus itens.",
                13, MUTED, false);
        content.addView(freeNote);
        addLibraryGame(
                "Fortnite",
                "Grátis · Xbox Cloud Gaming",
                "Jogar na nuvem (Xbox)",
                () -> openUrl("https://www.xbox.com/play/games/fortnite/BT5P2X999VH2"));
        addLibraryGame(
                "Counter-Strike 2",
                "Grátis para jogar · Steam",
                () -> openStore("730"));
        addLibraryGame(
                "Dota 2",
                "Grátis para jogar · Steam",
                () -> openStore("570"));
        addLibraryGame(
                "Warframe",
                "Grátis para jogar · Steam",
                () -> openStore("230410"));
        addLibraryGame(
                "Apex Legends",
                "Grátis para jogar · Steam",
                () -> openStore("1172470"));
        addLibraryGame(
                "Team Fortress 2",
                "Grátis para jogar · Steam",
                () -> openStore("440"));
        addLibraryGame(
                "War Thunder",
                "Grátis para jogar · Steam",
                () -> openStore("236390"));

        section("Jogos pagos");
        addLibraryGame(
                "Euro Truck Simulator 2",
                "Pago · Steam (pode haver promoções)",
                () -> openStore("227300"));

        TextView notice = text(
                "Importante: este app não fornece PCs nem transmite jogos sozinho. "
                        + "O host precisa estar ligado, autorizado e executar um serviço "
                        + "de streaming compatível. Jogos e compras ficam na Steam.",
                14, TEXT, false);
        notice.setPadding(dp(14), dp(14), dp(14), dp(14));
        notice.setBackground(panelBackground());
        LinearLayout.LayoutParams noticeParams = params(-1, -2);
        noticeParams.topMargin = dp(18);
        content.addView(notice, noticeParams);

        section("Servidor da API");
        serverInput = input("Endereço da API, ex.: http://192.168.1.10:8000");
        content.addView(serverInput);

        Button hostsButton = button("Procurar PCs host autorizados");
        content.addView(hostsButton, topParams());
        hostsButton.setOnClickListener(v -> loadHosts());

        Button sessionButton = button("Iniciar sessão no host disponível");
        content.addView(sessionButton, topParams());
        sessionButton.setOnClickListener(v -> startSession());

        section("Catálogo Steam");
        searchInput = input("Buscar jogo");
        content.addView(searchInput);
        Button searchButton = button("Buscar na loja Steam");
        content.addView(searchButton, topParams());
        searchButton.setOnClickListener(v -> searchGames());

        section("Resultados");
        addResult("Defina o endereço da API para começar.", null, null);
    }

    private void loadHosts() {
        String base = serverBase();
        if (base == null) return;
        request("GET", base + "/hosts", null, result -> {
            clearResults();
            JSONArray hosts = result.optJSONArray("hosts");
            if (hosts == null || hosts.length() == 0) {
                addResult("Nenhum host autorizado está online agora.", null, null);
                return;
            }
            for (int i = 0; i < hosts.length(); i++) {
                JSONObject host = hosts.optJSONObject(i);
                if (host == null) continue;
                addResult(
                        host.optString("name", "PC host")
                                + "\n" + host.optString("gpu", "GPU desconhecida")
                                + " · " + host.optInt("ram_gb") + " GB RAM"
                                + "\n" + host.optString("address"),
                        null,
                        null);
            }
        });
    }

    private void searchGames() {
        String base = serverBase();
        if (base == null) return;
        String query = searchInput.getText().toString().trim();
        if (query.isEmpty()) {
            message("Digite o nome de um jogo.");
            return;
        }
        hideKeyboard();
        String encoded = Uri.encode(query);
        request("GET", base + "/catalog/search?q=" + encoded + "&limit=20", null, result -> {
            clearResults();
            JSONArray items = result.optJSONArray("items");
            if (items == null || items.length() == 0) {
                addResult("Nenhum resultado encontrado.", null, null);
                return;
            }
            for (int i = 0; i < items.length(); i++) {
                JSONObject game = items.optJSONObject(i);
                if (game == null) continue;
                String appId = game.optString("appid");
                String price = game.optJSONObject("price") == null
                        ? "Ver preço na Steam"
                        : game.optJSONObject("price").optString("final_formatted", "Ver preço na Steam");
                addResult(
                        game.optString("name") + "\n" + price,
                        "Abrir loja",
                        () -> openStore(appId));
            }
        });
    }

    private void startSession() {
        String base = serverBase();
        if (base == null) return;
        try {
            JSONObject body = new JSONObject();
            body.put("user_id", "android-user");
            if (selectedAppId != null) body.put("steam_app_id", selectedAppId);
            request("POST", base + "/sessions", body, result -> {
                JSONObject host = result.optJSONObject("host");
                String name = host == null ? "host" : host.optString("name", "host");
                String address = host == null ? "" : host.optString("address", "");
                addResult(
                        "Sessão reservada em " + name + ".\n"
                                + "Host: " + address + "\n"
                                + "Abra o cliente de streaming configurado para conectar.",
                        null,
                        null);
                message("Host reservado. O streaming exige o cliente do host.");
            });
        } catch (Exception e) {
            message("Não foi possível preparar a sessão.");
        }
    }

    private void openStore(String appId) {
        selectedAppId = appId;
        openUrl("https://store.steampowered.com/app/" + appId + "/");
    }

    private void openUrl(String url) {
        try {
            startActivity(new Intent(
                    Intent.ACTION_VIEW,
                    Uri.parse(url)));
        } catch (Exception e) {
            message("Não foi possível abrir a loja.");
        }
    }

    private void addLibraryGame(String name, String details, Runnable openStore) {
        addLibraryGame(name, details, "Abrir loja oficial", openStore);
    }

    private void addLibraryGame(String name, String details, String action, Runnable onClick) {
        TextView card = text(name + "\n" + details + "\n" + action + "  →", 14, TEXT, false);
        card.setPadding(dp(14), dp(12), dp(14), dp(12));
        card.setBackground(panelBackground());
        LinearLayout.LayoutParams lp = params(-1, -2);
        lp.topMargin = dp(8);
        content.addView(card, lp);
        card.setOnClickListener(v -> onClick.run());
    }

    private interface Success {
        void accept(JSONObject result);
    }

    private void request(String method, String address, JSONObject body, Success success) {
        worker.execute(() -> {
            HttpURLConnection connection = null;
            try {
                connection = (HttpURLConnection) new URL(address).openConnection();
                connection.setRequestMethod(method);
                connection.setConnectTimeout(8000);
                connection.setReadTimeout(12000);
                connection.setRequestProperty("Accept", "application/json");
                if (body != null) {
                    connection.setDoOutput(true);
                    connection.setRequestProperty("Content-Type", "application/json");
                    try (OutputStream output = connection.getOutputStream()) {
                        output.write(body.toString().getBytes(StandardCharsets.UTF_8));
                    }
                }
                int status = connection.getResponseCode();
                InputStream stream = status >= 200 && status < 300
                        ? connection.getInputStream() : connection.getErrorStream();
                StringBuilder response = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(stream, StandardCharsets.UTF_8))) {
                    String line;
                    while ((line = reader.readLine()) != null) response.append(line);
                }
                JSONObject json = new JSONObject(response.toString());
                if (status < 200 || status >= 300) {
                    String detail = json.optString("detail", "Erro HTTP " + status);
                    runOnUiThread(() -> message(detail));
                } else {
                    runOnUiThread(() -> success.accept(json));
                }
            } catch (Exception e) {
                runOnUiThread(() -> message("Falha ao acessar a API. Verifique o endereço e a conexão."));
            } finally {
                if (connection != null) connection.disconnect();
            }
        });
    }

    private String serverBase() {
        String base = serverInput.getText().toString().trim().replaceAll("/+$", "");
        if (!base.startsWith("http://") && !base.startsWith("https://")) {
            message("Informe o endereço completo da API, incluindo http:// ou https://.");
            return null;
        }
        return base;
    }

    private void section(String label) {
        TextView view = text(label, 18, TEXT, true);
        LinearLayout.LayoutParams lp = params(-1, -2);
        lp.topMargin = dp(22);
        lp.bottomMargin = dp(9);
        content.addView(view, lp);
    }

    private EditText input(String hint) {
        EditText field = new EditText(this);
        field.setSingleLine(true);
        field.setTextSize(15);
        field.setTextColor(TEXT);
        field.setHintTextColor(MUTED);
        field.setHint(hint);
        field.setPadding(dp(14), dp(12), dp(14), dp(12));
        field.setBackground(panelBackground());
        return field;
    }

    private Button button(String label) {
        Button button = new Button(this);
        button.setText(label);
        button.setTextColor(TEXT);
        button.setAllCaps(false);
        button.setTextSize(15);
        button.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        button.setBackground(roundBackground(ACCENT));
        return button;
    }

    private void addResult(String label, String action, Runnable click) {
        TextView card = text(label, 14, TEXT, false);
        card.setPadding(dp(14), dp(13), dp(14), dp(13));
        card.setBackground(panelBackground());
        LinearLayout.LayoutParams lp = params(-1, -2);
        lp.bottomMargin = dp(9);
        content.addView(card, lp);
        if (action != null && click != null) {
            TextView link = text(action + "  →", 14, ACCENT, true);
            link.setPadding(dp(14), 0, dp(14), dp(12));
            content.addView(link);
            link.setOnClickListener(v -> click.run());
            card.setOnClickListener(v -> click.run());
        }
    }

    private void clearResults() {
        int start = content.getChildCount();
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if (child instanceof TextView && "Resultados".contentEquals(((TextView) child).getText())) {
                start = i + 1;
                break;
            }
        }
        while (content.getChildCount() > start) content.removeViewAt(start);
    }

    private TextView text(String value, int size, int color, boolean bold) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return view;
    }

    private GradientDrawable panelBackground() {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(PANEL);
        shape.setCornerRadius(dp(14));
        return shape;
    }

    private GradientDrawable roundBackground(int color) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(14));
        return shape;
    }

    private LinearLayout.LayoutParams params(int width, int height) {
        return new LinearLayout.LayoutParams(width, height);
    }

    private LinearLayout.LayoutParams topParams() {
        LinearLayout.LayoutParams lp = params(-1, -2);
        lp.topMargin = dp(9);
        return lp;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    private void hideKeyboard() {
        InputMethodManager imm = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
        if (imm != null) imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
    }

    private void message(String value) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show();
    }
}

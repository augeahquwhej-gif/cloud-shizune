package com.samurai.gamehub;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.View;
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

        TextView title = text("CLOUD PC  /  SHIZUNE", 13, ACCENT, true);
        title.setLetterSpacing(0.12f);
        content.addView(title);

        TextView hero = text("Seu PC virtual.\nEm qualquer tela.", 29, TEXT, true);
        LinearLayout.LayoutParams heroParams = params(-1, -2);
        heroParams.topMargin = dp(12);
        content.addView(hero, heroParams);

        TextView intro = text(
                "Cloud PC Shizune é um protótipo de acesso a PCs remotos autorizados.",
                15, MUTED, false);
        LinearLayout.LayoutParams introParams = params(-1, -2);
        introParams.topMargin = dp(10);
        content.addView(intro, introParams);

        TextView statusCard = text(
                "STATUS  ·  MODO DEMONSTRAÇÃO\n"
                        + "Nenhuma máquina virtual está provisionada. O serviço atual "
                        + "apenas localiza e reserva PCs host autorizados; ainda não "
                        + "transmite uma área de trabalho nem oferece um Windows virtual.",
                14, TEXT, false);
        statusCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        statusCard.setBackground(panelBackground());
        LinearLayout.LayoutParams statusParams = params(-1, -2);
        statusParams.topMargin = dp(18);
        content.addView(statusCard, statusParams);

        TextView planCard = text(
                "PERFIL PRETENDIDO\nArmazenamento: 500 GB\n"
                        + "Ainda não provisionado — capacidade exibida como requisito, "
                        + "não como recurso disponível.",
                14, TEXT, false);
        planCard.setPadding(dp(14), dp(14), dp(14), dp(14));
        planCard.setBackground(panelBackground());
        LinearLayout.LayoutParams planParams = params(-1, -2);
        planParams.topMargin = dp(10);
        content.addView(planCard, planParams);

        section("Conectar ao serviço");
        serverInput = input("Endereço da API, ex.: http://192.168.1.10:8000");
        content.addView(serverInput);

        Button hostsButton = button("Procurar hosts autorizados");
        content.addView(hostsButton, topParams());
        hostsButton.setOnClickListener(v -> loadHosts());

        Button sessionButton = button("Reservar um Cloud PC");
        content.addView(sessionButton, topParams());
        sessionButton.setOnClickListener(v -> startSession());

        TextView requirements = text(
                "Para uma sessão real, o serviço precisa de um PC/VM com Windows, "
                        + "GPU, host de streaming e infraestrutura mantida pelo operador. "
                        + "Não insira senhas da Microsoft ou da Steam neste protótipo.",
                13, MUTED, false);
        LinearLayout.LayoutParams requirementsParams = params(-1, -2);
        requirementsParams.topMargin = dp(18);
        content.addView(requirements, requirementsParams);

        section("Hosts disponíveis");
        addResult("Informe o endereço da API para consultar os hosts.", null, null);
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
                                + "\nHost autorizado · " + host.optString("gpu", "GPU desconhecida")
                                + " · " + host.optInt("ram_gb") + " GB RAM"
                                + "\n" + host.optString("address"),
                        null,
                        null);
            }
        });
    }

    private void startSession() {
        String base = serverBase();
        if (base == null) return;
        try {
            JSONObject body = new JSONObject();
            body.put("user_id", "android-user");
            request("POST", base + "/sessions", body, result -> {
                JSONObject host = result.optJSONObject("host");
                String name = host == null ? "host" : host.optString("name", "host");
                String address = host == null ? "" : host.optString("address", "");
                addResult(
                        "RESERVA CRIADA · NÃO É UMA SESSÃO DE STREAMING\n"
                                + "Host: " + name + "\nEndereço: " + address + "\n"
                                + "O serviço ainda não inicia uma VM nem transmite o desktop.",
                        null,
                        null);
                message("Reserva concluída. A transmissão ainda não está disponível.");
            });
        } catch (Exception e) {
            message("Não foi possível preparar a sessão.");
        }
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
            if (child instanceof TextView && "Hosts disponíveis".contentEquals(((TextView) child).getText())) {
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

    private void message(String value) {
        Toast.makeText(this, value, Toast.LENGTH_LONG).show();
    }
}

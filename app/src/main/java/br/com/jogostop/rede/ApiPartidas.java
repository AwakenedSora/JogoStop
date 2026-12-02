package br.com.jogostop.rede;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import br.com.jogostop.dados.Preferencias;

/**
 * Cliente do WebService de partidas (HTTP + JSON) usando HttpURLConnection.
 *
 * As requisições rodam em uma thread de fundo e o resultado volta na thread principal.
 * Toda requisição e resposta é registrada no Logcat com a tag {@value #TAG}
 * (filtre por "STOP_HTTP" no Android Studio para ver o JSON enviado e recebido).
 */
public class ApiPartidas {

    public static final String TAG = "STOP_HTTP";
    public static final String ORDEM_RECENTES = "recentes";
    public static final String ORDEM_PONTUACAO = "pontuacao";

    private static final int TIMEOUT_CONEXAO_MS = 5000;
    private static final int TIMEOUT_LEITURA_MS = 8000;
    private static final ExecutorService EXECUTOR = Executors.newFixedThreadPool(3);

    /** Retorno assíncrono, sempre entregue na thread principal. */
    public interface Retorno<T> {
        void sucesso(T dados, String resumoHttp);

        void falha(String mensagem, String resumoHttp);
    }

    private final Handler principal = new Handler(Looper.getMainLooper());
    private final String urlBase;

    public ApiPartidas(String urlBase) {
        String url = urlBase == null ? "" : urlBase.trim();
        while (url.endsWith("/")) url = url.substring(0, url.length() - 1);
        this.urlBase = url;
    }

    // ------------------------------------------------------------------ POST /partidas

    /**
     * Registra a partida no servidor. Se não houver conexão (ou o servidor falhar com 5xx),
     * a partida é guardada em {@code filaOffline} para ser reenviada depois.
     */
    public void registrarPartida(Partida partida, Preferencias filaOffline, Retorno<Partida> retorno) {
        EXECUTOR.execute(() -> {
            RespostaHttp resposta = null;
            try {
                resposta = executar("POST", urlBase + "/partidas", partida.toJson().toString());
                if (resposta.ok()) {
                    Partida salva = Partida.fromJson(new JSONObject(resposta.corpo));
                    entregarSucesso(retorno, salva, resposta.resumo());
                    return;
                }
                if (resposta.codigo >= 500 && filaOffline != null) filaOffline.adicionarPendente(partida);
                entregarFalha(retorno, "O servidor respondeu HTTP " + resposta.codigo + extrairErro(resposta.corpo),
                        resposta.resumo());
            } catch (IOException e) {
                if (filaOffline != null) filaOffline.adicionarPendente(partida);
                entregarFalha(retorno, "Sem conexão com o servidor. A partida será enviada depois.",
                        resumoFalha("POST", urlBase + "/partidas", e));
            } catch (JSONException e) {
                entregarFalha(retorno, "O servidor devolveu um JSON inválido.",
                        resposta != null ? resposta.resumo() : "");
            }
        });
    }

    // ------------------------------------------------------------------ GET /partidas

    /**
     * Consulta as partidas. {@code ordem} é {@link #ORDEM_RECENTES} ou {@link #ORDEM_PONTUACAO}.
     * A lista também é ordenada e limitada aqui, para funcionar mesmo com outro backend.
     */
    public void listarPartidas(String ordem, int limite, Retorno<List<Partida>> retorno) {
        String endereco = urlBase + "/partidas?ordem=" + ordem + "&limite=" + limite;
        EXECUTOR.execute(() -> {
            RespostaHttp resposta = null;
            try {
                resposta = executar("GET", endereco, null);
                if (!resposta.ok()) {
                    entregarFalha(retorno, "O servidor respondeu HTTP " + resposta.codigo + extrairErro(resposta.corpo),
                            resposta.resumo());
                    return;
                }
                JSONArray array = new JSONArray(resposta.corpo);
                List<Partida> partidas = new ArrayList<>(array.length());
                for (int i = 0; i < array.length(); i++) {
                    partidas.add(Partida.fromJson(array.getJSONObject(i)));
                }
                if (ORDEM_PONTUACAO.equals(ordem)) {
                    partidas.sort(Comparator.comparingInt(Partida::getPontuacao).reversed());
                } else {
                    partidas.sort(Comparator.comparingLong(Partida::getInstanteMillis).reversed());
                }
                List<Partida> limitadas = new ArrayList<>(partidas.subList(0, Math.min(limite, partidas.size())));
                entregarSucesso(retorno, limitadas, resposta.resumo());
            } catch (IOException e) {
                entregarFalha(retorno, "Sem conexão com o servidor (" + urlBase + ").", resumoFalha("GET", endereco, e));
            } catch (JSONException e) {
                entregarFalha(retorno, "O servidor devolveu um JSON inválido.",
                        resposta != null ? resposta.resumo() : "");
            }
        });
    }

    // ------------------------------------------------------------------ fila offline

    /** Reenvia, em ordem, as partidas que ficaram pendentes. Retorna quantas foram enviadas. */
    public void enviarPendentes(Preferencias prefs, Retorno<Integer> retorno) {
        EXECUTOR.execute(() -> {
            List<Partida> pendentes = prefs.getPendentes();
            int enviadas = 0;
            String ultimoResumo = "";
            for (Partida partida : pendentes) {
                try {
                    RespostaHttp resposta = executar("POST", urlBase + "/partidas", partida.toJson().toString());
                    ultimoResumo = resposta.resumo();
                    if (resposta.ok() || (resposta.codigo >= 400 && resposta.codigo < 500)) {
                        // 2xx: enviada. 4xx: o servidor nunca vai aceitar, então descartamos.
                        prefs.removerPendente(partida.getIdLocal());
                        if (resposta.ok()) enviadas++;
                    } else {
                        break; // servidor com problema: tenta de novo mais tarde
                    }
                } catch (IOException e) {
                    ultimoResumo = resumoFalha("POST", urlBase + "/partidas", e);
                    break; // sem conexão: não adianta tentar as próximas
                }
            }
            if (enviadas == pendentes.size()) {
                entregarSucesso(retorno, enviadas, ultimoResumo);
            } else {
                entregarFalha(retorno, "Ainda há partidas pendentes", ultimoResumo);
            }
        });
    }

    // ------------------------------------------------------------------ HTTP

    private RespostaHttp executar(String metodo, String endereco, String corpoJson) throws IOException {
        long inicio = SystemClock.elapsedRealtime();
        HttpURLConnection conexao = (HttpURLConnection) new URL(endereco).openConnection();
        try {
            conexao.setRequestMethod(metodo);
            conexao.setConnectTimeout(TIMEOUT_CONEXAO_MS);
            conexao.setReadTimeout(TIMEOUT_LEITURA_MS);
            conexao.setRequestProperty("Accept", "application/json");
            Log.d(TAG, "--> " + metodo + " " + endereco);

            if (corpoJson != null) {
                byte[] bytes = corpoJson.getBytes(StandardCharsets.UTF_8);
                conexao.setDoOutput(true);
                conexao.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                conexao.setFixedLengthStreamingMode(bytes.length);
                Log.d(TAG, "    JSON enviado: " + corpoJson);
                try (OutputStream saida = conexao.getOutputStream()) {
                    saida.write(bytes);
                }
            }

            int codigo = conexao.getResponseCode();
            InputStream entrada = codigo >= 400 ? conexao.getErrorStream() : conexao.getInputStream();
            String corpo = entrada == null ? "" : lerTexto(entrada);
            long duracao = SystemClock.elapsedRealtime() - inicio;
            Log.d(TAG, "<-- HTTP " + codigo + " (" + duracao + " ms) " + metodo + " " + endereco);
            Log.d(TAG, "    JSON recebido: " + corpo);
            return new RespostaHttp(metodo, endereco, codigo, corpo, duracao);
        } catch (IOException e) {
            Log.w(TAG, "<-- FALHA " + metodo + " " + endereco + ": " + e);
            throw e;
        } finally {
            conexao.disconnect();
        }
    }

    private static String lerTexto(InputStream entrada) throws IOException {
        try (InputStream in = entrada) {
            ByteArrayOutputStream saida = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            int lidos;
            while ((lidos = in.read(buffer)) != -1) saida.write(buffer, 0, lidos);
            return saida.toString(StandardCharsets.UTF_8.name());
        }
    }

    /** Extrai a mensagem "erro" de um corpo JSON de erro, se houver. */
    private static String extrairErro(String corpo) {
        try {
            String erro = new JSONObject(corpo).optString("erro", "");
            return erro.isEmpty() ? "" : ": " + erro;
        } catch (JSONException e) {
            return "";
        }
    }

    private static String resumoFalha(String metodo, String endereco, IOException e) {
        return metodo + " " + endereco + " → sem resposta (" + e.getClass().getSimpleName() + ")";
    }

    private <T> void entregarSucesso(Retorno<T> retorno, T dados, String resumo) {
        principal.post(() -> retorno.sucesso(dados, resumo));
    }

    private <T> void entregarFalha(Retorno<T> retorno, String mensagem, String resumo) {
        principal.post(() -> retorno.falha(mensagem, resumo));
    }

    private static final class RespostaHttp {
        final String metodo;
        final String endereco;
        final int codigo;
        final String corpo;
        final long duracaoMs;

        RespostaHttp(String metodo, String endereco, int codigo, String corpo, long duracaoMs) {
            this.metodo = metodo;
            this.endereco = endereco;
            this.codigo = codigo;
            this.corpo = corpo;
            this.duracaoMs = duracaoMs;
        }

        boolean ok() {
            return codigo >= 200 && codigo < 300;
        }

        String resumo() {
            return metodo + " " + endereco + " → HTTP " + codigo + " · " + duracaoMs + " ms";
        }
    }
}

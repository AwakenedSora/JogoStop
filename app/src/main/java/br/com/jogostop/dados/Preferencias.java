package br.com.jogostop.dados;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

import br.com.jogostop.jogo.Dificuldade;
import br.com.jogostop.rede.Partida;

/**
 * Persistência local com SharedPreferences: recorde, apelido, dificuldade,
 * endereço do WebService e fila de partidas que ainda não foram enviadas.
 */
public class Preferencias {

    /** Endereço do computador hospedeiro visto de dentro do emulador Android. */
    public static final String URL_PADRAO = "http://10.0.2.2:3000";

    private static final String ARQUIVO = "jogo_stop_prefs";
    private static final String CHAVE_RECORDE = "recorde";
    private static final String CHAVE_APELIDO = "apelido";
    private static final String CHAVE_DIFICULDADE = "dificuldade";
    private static final String CHAVE_URL = "url_servidor";
    private static final String CHAVE_PENDENTES = "partidas_pendentes";

    /** A fila é lida/escrita pela UI e pela thread de rede. */
    private static final Object TRAVA_FILA = new Object();

    private final SharedPreferences prefs;

    public Preferencias(Context contexto) {
        prefs = contexto.getApplicationContext().getSharedPreferences(ARQUIVO, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------------ recorde

    public int getRecorde() {
        return prefs.getInt(CHAVE_RECORDE, 0);
    }

    /** Salva a pontuação como recorde se ela for maior. Retorna true se for um novo recorde. */
    public boolean atualizarRecordeSeMaior(int pontuacao) {
        if (pontuacao > getRecorde()) {
            prefs.edit().putInt(CHAVE_RECORDE, pontuacao).apply();
            return true;
        }
        return false;
    }

    // ------------------------------------------------------------------ configurações

    public String getApelido() {
        return prefs.getString(CHAVE_APELIDO, "");
    }

    public void setApelido(String apelido) {
        prefs.edit().putString(CHAVE_APELIDO, apelido).apply();
    }

    public Dificuldade getDificuldade() {
        return Dificuldade.deNome(prefs.getString(CHAVE_DIFICULDADE, Dificuldade.NORMAL.name()));
    }

    public void setDificuldade(Dificuldade dificuldade) {
        prefs.edit().putString(CHAVE_DIFICULDADE, dificuldade.name()).apply();
    }

    public String getUrlServidor() {
        return prefs.getString(CHAVE_URL, URL_PADRAO);
    }

    public void setUrlServidor(String url) {
        prefs.edit().putString(CHAVE_URL, url).apply();
    }

    // ------------------------------------------------------------------ fila offline

    public List<Partida> getPendentes() {
        synchronized (TRAVA_FILA) {
            JSONArray array = lerFila();
            List<Partida> lista = new ArrayList<>(array.length());
            for (int i = 0; i < array.length(); i++) {
                JSONObject obj = array.optJSONObject(i);
                if (obj != null) lista.add(Partida.fromJson(obj));
            }
            return lista;
        }
    }

    public int contarPendentes() {
        synchronized (TRAVA_FILA) {
            return lerFila().length();
        }
    }

    public void adicionarPendente(Partida partida) {
        synchronized (TRAVA_FILA) {
            JSONArray array = lerFila();
            array.put(partida.toJson());
            prefs.edit().putString(CHAVE_PENDENTES, array.toString()).apply();
        }
    }

    public void removerPendente(String idLocal) {
        if (idLocal == null) return;
        synchronized (TRAVA_FILA) {
            JSONArray atual = lerFila();
            JSONArray nova = new JSONArray();
            for (int i = 0; i < atual.length(); i++) {
                JSONObject obj = atual.optJSONObject(i);
                if (obj != null && !idLocal.equals(obj.optString("idLocal"))) nova.put(obj);
            }
            prefs.edit().putString(CHAVE_PENDENTES, nova.toString()).apply();
        }
    }

    private JSONArray lerFila() {
        try {
            return new JSONArray(prefs.getString(CHAVE_PENDENTES, "[]"));
        } catch (JSONException e) {
            return new JSONArray();
        }
    }
}

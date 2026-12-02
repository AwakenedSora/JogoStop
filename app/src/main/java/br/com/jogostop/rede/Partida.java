package br.com.jogostop.rede;

import org.json.JSONException;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

/**
 * Registro de uma partida, no mesmo formato JSON trocado com o WebService:
 *
 * <pre>
 * {
 *   "id": 7,                                 // gerado pelo servidor
 *   "jogador": "Ana",
 *   "data": "2026-11-30T20:15:03-03:00",     // ISO 8601
 *   "pontuacao": 152,
 *   "duracaoSegundos": 134,
 *   "novoRecorde": true,
 *   "dificuldade": "NORMAL",
 *   "acertos": 12,
 *   "rodadas": 3,
 *   "idLocal": "c0a8…"                       // gerado no app, evita duplicar reenvios
 * }
 * </pre>
 */
public class Partida {

    private static final DateTimeFormatter FORMATO_EXIBICAO = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private String id;
    private final String idLocal;
    private final String jogador;
    private final String data;
    private final int pontuacao;
    private final int duracaoSegundos;
    private final boolean novoRecorde;
    private final String dificuldade;
    private final int acertos;
    private final int rodadas;

    /** Cria uma partida nova (ainda sem id do servidor). */
    public Partida(String jogador, String data, int pontuacao, int duracaoSegundos, boolean novoRecorde,
                   String dificuldade, int acertos, int rodadas) {
        this(null, UUID.randomUUID().toString(), jogador, data, pontuacao, duracaoSegundos, novoRecorde,
                dificuldade, acertos, rodadas);
    }

    private Partida(String id, String idLocal, String jogador, String data, int pontuacao, int duracaoSegundos,
                    boolean novoRecorde, String dificuldade, int acertos, int rodadas) {
        this.id = id;
        this.idLocal = idLocal;
        this.jogador = jogador;
        this.data = data;
        this.pontuacao = pontuacao;
        this.duracaoSegundos = duracaoSegundos;
        this.novoRecorde = novoRecorde;
        this.dificuldade = dificuldade;
        this.acertos = acertos;
        this.rodadas = rodadas;
    }

    /** Data/hora atual em ISO 8601 com fuso, ex.: 2026-11-30T20:15:03-03:00. */
    public static String agoraIso() {
        return OffsetDateTime.now().truncatedTo(ChronoUnit.SECONDS).format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    public JSONObject toJson() {
        try {
            JSONObject json = new JSONObject();
            if (id != null) json.put("id", id);
            json.put("jogador", jogador);
            json.put("data", data);
            json.put("pontuacao", pontuacao);
            json.put("duracaoSegundos", duracaoSegundos);
            json.put("novoRecorde", novoRecorde);
            json.put("dificuldade", dificuldade);
            json.put("acertos", acertos);
            json.put("rodadas", rodadas);
            if (idLocal != null) json.put("idLocal", idLocal);
            return json;
        } catch (JSONException e) {
            throw new IllegalStateException("Erro ao montar o JSON da partida", e);
        }
    }

    public static Partida fromJson(JSONObject json) {
        Object idBruto = json.opt("id");
        return new Partida(
                idBruto == null || idBruto == JSONObject.NULL ? null : String.valueOf(idBruto),
                textoOuNulo(json, "idLocal"),
                json.optString("jogador", "?"),
                json.optString("data", ""),
                json.optInt("pontuacao", 0),
                json.optInt("duracaoSegundos", 0),
                json.optBoolean("novoRecorde", false),
                textoOuNulo(json, "dificuldade"),
                json.optInt("acertos", 0),
                json.optInt("rodadas", 0));
    }

    private static String textoOuNulo(JSONObject json, String chave) {
        return json.isNull(chave) ? null : json.optString(chave, null);
    }

    /** Converte a data ISO em milissegundos (0 se o formato for desconhecido). */
    public long getInstanteMillis() {
        if (data == null || data.isEmpty()) return 0;
        try {
            return OffsetDateTime.parse(data).toInstant().toEpochMilli();
        } catch (DateTimeParseException ignorado) {
            // tenta outros formatos abaixo
        }
        try {
            return Instant.parse(data).toEpochMilli();
        } catch (DateTimeParseException ignorado) {
            // tenta outros formatos abaixo
        }
        try {
            return LocalDateTime.parse(data).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        } catch (DateTimeParseException e) {
            return 0;
        }
    }

    /** Data no formato dd/MM/yyyy HH:mm, no fuso do aparelho. */
    public String getDataFormatada() {
        long millis = getInstanteMillis();
        if (millis == 0) return data;
        return Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).format(FORMATO_EXIBICAO);
    }

    public String getId() { return id; }
    public String getIdLocal() { return idLocal; }
    public String getJogador() { return jogador; }
    public String getData() { return data; }
    public int getPontuacao() { return pontuacao; }
    public int getDuracaoSegundos() { return duracaoSegundos; }
    public boolean isNovoRecorde() { return novoRecorde; }
    public String getDificuldade() { return dificuldade; }
    public int getAcertos() { return acertos; }
    public int getRodadas() { return rodadas; }
}

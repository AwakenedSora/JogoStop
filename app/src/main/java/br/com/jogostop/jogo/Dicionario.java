package br.com.jogostop.jogo;

import android.content.Context;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Dicionário de palavras aceitas em cada categoria.
 * As palavras ficam em app/src/main/assets/palavras.json e podem ser ampliadas livremente.
 */
public class Dicionario {

    private static final String ARQUIVO = "palavras.json";
    private static Dicionario instancia;

    private final List<Categoria> categorias;
    private final Map<String, Set<String>> palavras = new HashMap<>();

    public Dicionario(List<Categoria> categorias, Map<String, ? extends Collection<String>> palavrasPorCategoria) {
        this.categorias = Collections.unmodifiableList(new ArrayList<>(categorias));
        for (Map.Entry<String, ? extends Collection<String>> entrada : palavrasPorCategoria.entrySet()) {
            Set<String> normalizadas = new HashSet<>();
            for (String palavra : entrada.getValue()) {
                normalizadas.add(normalizar(palavra));
            }
            palavras.put(entrada.getKey(), normalizadas);
        }
    }

    /** Carrega (uma única vez) o dicionário a partir da pasta assets. */
    public static synchronized Dicionario obter(Context contexto) {
        if (instancia == null) {
            instancia = carregarDosAssets(contexto.getApplicationContext());
        }
        return instancia;
    }

    private static Dicionario carregarDosAssets(Context contexto) {
        try (InputStream entrada = contexto.getAssets().open(ARQUIVO)) {
            JSONArray lista = new JSONObject(lerTexto(entrada)).getJSONArray("categorias");
            List<Categoria> categorias = new ArrayList<>();
            Map<String, List<String>> palavras = new LinkedHashMap<>();
            for (int i = 0; i < lista.length(); i++) {
                JSONObject obj = lista.getJSONObject(i);
                Categoria categoria = new Categoria(obj.getString("id"), obj.getString("titulo"), obj.getString("dica"));
                JSONArray arrayPalavras = obj.getJSONArray("palavras");
                List<String> lidas = new ArrayList<>(arrayPalavras.length());
                for (int j = 0; j < arrayPalavras.length(); j++) {
                    lidas.add(arrayPalavras.getString(j));
                }
                categorias.add(categoria);
                palavras.put(categoria.id, lidas);
            }
            return new Dicionario(categorias, palavras);
        } catch (IOException | JSONException e) {
            throw new IllegalStateException("Não foi possível carregar o dicionário " + ARQUIVO, e);
        }
    }

    private static String lerTexto(InputStream entrada) throws IOException {
        ByteArrayOutputStream saida = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int lidos;
        while ((lidos = entrada.read(buffer)) != -1) {
            saida.write(buffer, 0, lidos);
        }
        return saida.toString(StandardCharsets.UTF_8.name());
    }

    /**
     * Deixa o texto num formato comparável: minúsculas, sem acentos, hífen vira espaço,
     * sem pontuação e sem espaços duplicados. Ex.: "  São-Paulo! " -> "sao paulo".
     */
    public static String normalizar(String texto) {
        if (texto == null) return "";
        String s = Normalizer.normalize(texto.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFD);
        s = s.replaceAll("\\p{M}", "");          // remove acentos e cedilha
        s = s.replace('-', ' ');
        s = s.replaceAll("[^a-z0-9 ]", "");
        s = s.replaceAll("\\s+", " ").trim();
        return s;
    }

    /** Valida uma resposta para a categoria e a letra informadas. */
    public Validacao validar(String categoriaId, char letra, String resposta) {
        String palavra = normalizar(resposta);
        if (palavra.isEmpty()) return Validacao.VAZIA;

        String inicial = normalizar(String.valueOf(letra));
        if (inicial.isEmpty() || palavra.charAt(0) != inicial.charAt(0)) return Validacao.LETRA_ERRADA;

        Set<String> aceitas = palavras.get(categoriaId);
        if (aceitas == null) return Validacao.NAO_ENCONTRADA;
        if (aceitas.contains(palavra)) return Validacao.VALIDA;

        // Tolerância a plural simples: "bananas" -> "banana", "pastéis" não entra.
        if (palavra.endsWith("es") && aceitas.contains(palavra.substring(0, palavra.length() - 2))) {
            return Validacao.VALIDA;
        }
        if (palavra.endsWith("s") && aceitas.contains(palavra.substring(0, palavra.length() - 1))) {
            return Validacao.VALIDA;
        }
        return Validacao.NAO_ENCONTRADA;
    }

    public List<Categoria> getCategorias() {
        return categorias;
    }
}

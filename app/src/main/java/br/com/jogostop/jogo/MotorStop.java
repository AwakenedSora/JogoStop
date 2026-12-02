package br.com.jogostop.jogo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Regras do STOP solo. Não depende de nada do Android, por isso é testável com JUnit.
 *
 * Uma partida tem {@link #TOTAL_RODADAS} rodadas. Em cada uma, sorteia-se uma letra
 * (sem repetir) e algumas categorias. Pontuação da rodada:
 *  - 10 pontos por palavra válida;
 *  - +20 se todas as categorias estiverem corretas (rodada perfeita);
 *  - +1 ponto por segundo restante se o jogador apertar STOP com a rodada perfeita;
 *  - tudo multiplicado pelo multiplicador da dificuldade.
 */
public class MotorStop {

    public static final int TOTAL_RODADAS = 3;
    public static final int PONTOS_POR_PALAVRA = 10;
    public static final int BONUS_RODADA_PERFEITA = 20;

    /** Letras sorteáveis: as que têm palavras suficientes na maioria das categorias. */
    static final String LETRAS = "ABCDEFGIJLMNOPRSTV";

    private final Dicionario dicionario;
    private final Dificuldade dificuldade;
    private final Random random;

    private final List<Character> letrasUsadas = new ArrayList<>();
    private final List<ResultadoRodada> resultados = new ArrayList<>();
    private List<Categoria> categoriasAtuais = Collections.emptyList();
    private int rodadaAtual;
    private char letraAtual;
    private int pontuacaoTotal;

    public MotorStop(Dicionario dicionario, Dificuldade dificuldade) {
        this(dicionario, dificuldade, new Random());
    }

    public MotorStop(Dicionario dicionario, Dificuldade dificuldade, Random random) {
        this.dicionario = dicionario;
        this.dificuldade = dificuldade;
        this.random = random;
    }

    /** Sorteia letra e categorias da próxima rodada. */
    public void iniciarRodada() {
        if (rodadaAtual >= TOTAL_RODADAS) {
            throw new IllegalStateException("A partida já teve todas as rodadas");
        }
        rodadaAtual++;
        letraAtual = sortearLetraInedita();

        List<Categoria> todas = new ArrayList<>(dicionario.getCategorias());
        Collections.shuffle(todas, random);
        int quantidade = Math.min(dificuldade.categoriasPorRodada, todas.size());
        categoriasAtuais = new ArrayList<>(todas.subList(0, quantidade));
    }

    private char sortearLetraInedita() {
        List<Character> disponiveis = new ArrayList<>();
        for (char c : LETRAS.toCharArray()) {
            if (!letrasUsadas.contains(c)) disponiveis.add(c);
        }
        char letra = disponiveis.get(random.nextInt(disponiveis.size()));
        letrasUsadas.add(letra);
        return letra;
    }

    /** Letra qualquer, usada só na animação de "sorteio". */
    public char letraAleatoria() {
        return LETRAS.charAt(random.nextInt(LETRAS.length()));
    }

    public Validacao validar(int indiceCategoria, String resposta) {
        return dicionario.validar(categoriasAtuais.get(indiceCategoria).id, letraAtual, resposta);
    }

    /** Pontos que a rodada atual já vale (sem bônus) — usado no placar em tempo real. */
    public int pontosParciais(List<String> respostas) {
        return aplicarMultiplicador(contarAcertos(respostas) * PONTOS_POR_PALAVRA);
    }

    /** Placar exibido durante a rodada: total acumulado + parcial da rodada atual. */
    public int pontuacaoAoVivo(List<String> respostas) {
        return pontuacaoTotal + pontosParciais(respostas);
    }

    private int contarAcertos(List<String> respostas) {
        int acertos = 0;
        for (int i = 0; i < categoriasAtuais.size() && i < respostas.size(); i++) {
            if (validar(i, respostas.get(i)) == Validacao.VALIDA) acertos++;
        }
        return acertos;
    }

    /**
     * Encerra a rodada atual e soma os pontos.
     *
     * @param stopAcionado      true se o jogador apertou STOP; false se o tempo acabou
     * @param segundosRestantes tempo que sobrou no cronômetro
     * @param segundosUsados    tempo efetivamente jogado na rodada
     */
    public ResultadoRodada encerrarRodada(List<String> respostas, boolean stopAcionado,
                                          int segundosRestantes, int segundosUsados) {
        if (rodadaAtual == 0 || resultados.size() >= rodadaAtual) {
            throw new IllegalStateException("Nenhuma rodada em andamento");
        }
        List<ResultadoRodada.Item> itens = new ArrayList<>();
        int acertos = 0;
        for (int i = 0; i < categoriasAtuais.size(); i++) {
            String resposta = i < respostas.size() && respostas.get(i) != null ? respostas.get(i).trim() : "";
            Validacao v = validar(i, resposta);
            int pontos = v == Validacao.VALIDA ? PONTOS_POR_PALAVRA : 0;
            if (v == Validacao.VALIDA) acertos++;
            itens.add(new ResultadoRodada.Item(categoriasAtuais.get(i), resposta, v, pontos));
        }

        boolean perfeita = acertos == categoriasAtuais.size();
        int bonusPerfeita = perfeita ? BONUS_RODADA_PERFEITA : 0;
        int bonusTempo = (perfeita && stopAcionado) ? Math.max(0, segundosRestantes) : 0;
        int total = aplicarMultiplicador(acertos * PONTOS_POR_PALAVRA + bonusPerfeita + bonusTempo);

        pontuacaoTotal += total;
        ResultadoRodada resultado = new ResultadoRodada(rodadaAtual, letraAtual, itens, acertos,
                bonusPerfeita, bonusTempo, dificuldade, total, stopAcionado, Math.max(0, segundosUsados));
        resultados.add(resultado);
        return resultado;
    }

    private int aplicarMultiplicador(int pontos) {
        return Math.round(pontos * dificuldade.multiplicadorPercentual / 100f);
    }

    /** true quando todas as rodadas foram jogadas e encerradas. */
    public boolean terminou() {
        return resultados.size() >= TOTAL_RODADAS;
    }

    public int getRodadaAtual() {
        return rodadaAtual;
    }

    public char getLetraAtual() {
        return letraAtual;
    }

    public List<Categoria> getCategoriasAtuais() {
        return Collections.unmodifiableList(categoriasAtuais);
    }

    public int getPontuacaoTotal() {
        return pontuacaoTotal;
    }

    public Dificuldade getDificuldade() {
        return dificuldade;
    }

    public int getAcertosTotais() {
        int soma = 0;
        for (ResultadoRodada r : resultados) soma += r.acertos;
        return soma;
    }

    public int getCategoriasTotais() {
        int soma = 0;
        for (ResultadoRodada r : resultados) soma += r.itens.size();
        return soma;
    }

    public int getDuracaoTotalSegundos() {
        int soma = 0;
        for (ResultadoRodada r : resultados) soma += r.segundosUsados;
        return soma;
    }
}

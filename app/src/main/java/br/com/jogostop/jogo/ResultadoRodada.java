package br.com.jogostop.jogo;

import java.util.Collections;
import java.util.List;

/** Resumo de uma rodada encerrada: respostas, bônus e total de pontos. */
public class ResultadoRodada {

    public static class Item {
        public final Categoria categoria;
        public final String resposta;
        public final Validacao validacao;
        public final int pontos;

        public Item(Categoria categoria, String resposta, Validacao validacao, int pontos) {
            this.categoria = categoria;
            this.resposta = resposta;
            this.validacao = validacao;
            this.pontos = pontos;
        }
    }

    public final int numero;
    public final char letra;
    public final List<Item> itens;
    public final int acertos;
    public final int bonusPerfeita;
    public final int bonusTempo;
    public final Dificuldade dificuldade;
    public final int total;
    public final boolean stopAcionado;
    public final int segundosUsados;

    public ResultadoRodada(int numero, char letra, List<Item> itens, int acertos, int bonusPerfeita,
                           int bonusTempo, Dificuldade dificuldade, int total, boolean stopAcionado,
                           int segundosUsados) {
        this.numero = numero;
        this.letra = letra;
        this.itens = Collections.unmodifiableList(itens);
        this.acertos = acertos;
        this.bonusPerfeita = bonusPerfeita;
        this.bonusTempo = bonusTempo;
        this.dificuldade = dificuldade;
        this.total = total;
        this.stopAcionado = stopAcionado;
        this.segundosUsados = segundosUsados;
    }

    public boolean isPerfeita() {
        return acertos == itens.size();
    }
}

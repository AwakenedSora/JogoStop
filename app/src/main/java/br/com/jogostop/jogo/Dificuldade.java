package br.com.jogostop.jogo;

/**
 * Níveis de dificuldade: mudam o tempo de cada rodada, a quantidade de
 * categorias a preencher e o multiplicador aplicado aos pontos.
 */
public enum Dificuldade {
    FACIL("Fácil", 90, 4, 100),
    NORMAL("Normal", 60, 5, 150),
    DIFICIL("Difícil", 40, 6, 200);

    public final String rotulo;
    public final int segundosPorRodada;
    public final int categoriasPorRodada;
    /** Multiplicador em porcentagem (150 = x1,5). */
    public final int multiplicadorPercentual;

    Dificuldade(String rotulo, int segundosPorRodada, int categoriasPorRodada, int multiplicadorPercentual) {
        this.rotulo = rotulo;
        this.segundosPorRodada = segundosPorRodada;
        this.categoriasPorRodada = categoriasPorRodada;
        this.multiplicadorPercentual = multiplicadorPercentual;
    }

    /** Texto do multiplicador, por exemplo "x1,5". */
    public String textoMultiplicador() {
        int inteiro = multiplicadorPercentual / 100;
        int decimal = (multiplicadorPercentual % 100) / 10;
        return decimal == 0 ? "x" + inteiro : "x" + inteiro + "," + decimal;
    }

    /** Converte o nome salvo (ex.: "NORMAL") de volta para o enum, com NORMAL como padrão. */
    public static Dificuldade deNome(String nome) {
        if (nome != null) {
            for (Dificuldade d : values()) {
                if (d.name().equals(nome)) return d;
            }
        }
        return NORMAL;
    }
}

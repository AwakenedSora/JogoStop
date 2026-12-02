package br.com.jogostop.jogo;

/** Resultado da validação de uma resposta digitada pelo jogador. */
public enum Validacao {
    /** Campo em branco. */
    VAZIA,
    /** A palavra não começa com a letra da rodada. */
    LETRA_ERRADA,
    /** Começa com a letra certa, mas não existe no dicionário da categoria. */
    NAO_ENCONTRADA,
    /** Palavra aceita: vale pontos. */
    VALIDA
}

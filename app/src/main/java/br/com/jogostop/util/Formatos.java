package br.com.jogostop.util;

import br.com.jogostop.jogo.Dificuldade;

/** Pequenas funções de formatação de texto. */
public final class Formatos {

    private Formatos() {
    }

    /** 134 -> "2min 14s"; 45 -> "45s". */
    public static String duracao(int segundos) {
        int min = segundos / 60;
        int seg = segundos % 60;
        if (min == 0) return seg + "s";
        return seg == 0 ? min + "min" : min + "min " + seg + "s";
    }

    /** "NORMAL" -> "Normal" (ou "—" se não informado). */
    public static String dificuldade(String nome) {
        if (nome == null || nome.isEmpty()) return "—";
        for (Dificuldade d : Dificuldade.values()) {
            if (d.name().equals(nome)) return d.rotulo;
        }
        return nome;
    }
}

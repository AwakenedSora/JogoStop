package br.com.jogostop.jogo;

/** Uma categoria do STOP (ex.: "Animal"), com uma dica curta exibida no campo. */
public class Categoria {

    public final String id;
    public final String titulo;
    public final String dica;

    public Categoria(String id, String titulo, String dica) {
        this.id = id;
        this.titulo = titulo;
        this.dica = dica;
    }
}

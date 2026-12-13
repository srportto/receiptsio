package br.com.srportto.gestaocomprovantesquery.domain.model;

/** Os dois tipos de template do catálogo; cada um tem tabela e rotas próprias. */
public enum TipoTemplate {
    ESTRUTURAL("estrutural"), VARIAVEL("variável");

    private final String nome;

    TipoTemplate(String nome) {
        this.nome = nome;
    }

    /** Nome em português para mensagens ao cliente. */
    public String nome() {
        return nome;
    }
}

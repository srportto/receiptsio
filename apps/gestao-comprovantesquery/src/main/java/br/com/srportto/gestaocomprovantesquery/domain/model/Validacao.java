package br.com.srportto.gestaocomprovantesquery.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.regex.Pattern;

/** Converte parâmetros em texto para tipos válidos, acumulando todos os erros em vez de parar no primeiro. */
final class Validacao {

    /** Mesmo pattern do contrato (IdModelo); o valor é usado como veio, sem strip. */
    private static final Pattern ID_MODELO = Pattern.compile("^[A-Z0-9_]{1,10}$");

    /** Só dígitos ASCII: recusa sinal ("+5"), espaço e dígitos de outros alfabetos que o parseInt aceitaria. */
    private static final Pattern INTEIRO = Pattern.compile("^[0-9]+$");

    /** UUID na forma canônica 8-4-4-4-12; o {@link UUID#fromString} sozinho aceitaria "1-1-1-1-1". */
    private static final Pattern UUID_CANONICO =
            Pattern.compile("^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$");

    /** Teto do filtro de nome, igual ao tamanho máximo de nome de campo e de template no command. */
    static final int NOME_MAXIMO = 100;

    private final List<ErroParametro> erros = new ArrayList<>();

    private static boolean ausente(String valor) {
        return valor == null || valor.isBlank();
    }

    /**
     * Filtro de nome (contém). Diferente dos demais filtros: ausente (null) não filtra, mas presente e vazio é erro,
     * porque um texto vazio de busca é quase sempre engano do cliente. Caractere de controle (ex.: NUL) também é
     * erro: o Postgres recusa NUL no ILIKE (SQLSTATE 22021) e viraria 500. O valor é usado como veio.
     */
    String nome(String valor) {
        if (valor == null) {
            return null;
        }
        if (valor.isBlank() || valor.length() > NOME_MAXIMO || contemControle(valor)) {
            erros.add(new ErroParametro("nome",
                    "deve ter de 1 a " + NOME_MAXIMO + " caracteres, sem caracteres de controle"));
            return null;
        }
        return valor;
    }

    private static boolean contemControle(String texto) {
        return texto.chars().anyMatch(Character::isISOControl);
    }

    /**
     * Filtro de indexador (posição 1 a 5): ausente (null) não restringe aquela posição; presente e vazio (ou só
     * espaços) é erro, pois um filtro vazio quase sempre é engano do cliente. O valor é usado como veio: a
     * comparação é igualdade estrita de texto (diferença de maiúsculas/minúsculas conta).
     */
    String indexador(int posicao, String valor) {
        if (valor == null) {
            return null;
        }
        if (valor.isBlank()) {
            erros.add(new ErroParametro("indexador" + posicao, "não pode ser vazio"));
            return null;
        }
        // O PostgreSQL não guarda U+0000 (o jsonb recusa): o filtro com NUL nunca casaria, então é erro do cliente.
        // Outros caracteres de controle (ex.: quebra de linha) são texto legítimo e a emissão também os aceita.
        if (valor.indexOf('\u0000') >= 0) {
            erros.add(new ErroParametro("indexador" + posicao, "não pode conter o caractere nulo"));
            return null;
        }
        return valor;
    }

    /** Parâmetro de consulta informado mais de uma vez: a requisição é ambígua, então o valor juntado não é validado. */
    void repetido(String nome) {
        erros.add(new ErroParametro(nome, "não pode ser repetido"));
    }

    /** Parâmetro de consulta fora do contrato (entrada estrita: nada é ignorado em silêncio). */
    void desconhecido(String nome) {
        erros.add(new ErroParametro(nome, "parâmetro de consulta desconhecido"));
    }

    /** Opcional: ausente ou em branco vale null. */
    TipoDado tipoDado(String valor) {
        if (ausente(valor)) {
            return null;
        }
        try {
            return TipoDado.valueOf(valor.strip());
        } catch (IllegalArgumentException e) {
            erros.add(new ErroParametro("tipoDado", "deve ser TEXTO, INTEIRO, DECIMAL, DATA, DATA_HORA, BOOLEANO ou UUID"));
            return null;
        }
    }

    /** Opcional: ausente ou em branco vale null. Situação de modelo (ATIVO, INATIVO) não vale para template. */
    SituacaoTemplate situacaoTemplate(String valor) {
        if (ausente(valor)) {
            return null;
        }
        try {
            return SituacaoTemplate.valueOf(valor.strip());
        } catch (IllegalArgumentException e) {
            erros.add(new ErroParametro("situacao", "deve ser RASCUNHO ou PUBLICADO"));
            return null;
        }
    }

    UUID idTemplate(String valor) {
        if (valor == null || !UUID_CANONICO.matcher(valor).matches()) {
            erros.add(new ErroParametro("idTemplate", "deve ser um UUID"));
            return null;
        }
        return UUID.fromString(valor);
    }

    /** Opcional: ausente ou em branco vale null. */
    Situacao situacao(String valor) {
        if (ausente(valor)) {
            return null;
        }
        try {
            return Situacao.valueOf(valor.strip());
        } catch (IllegalArgumentException e) {
            erros.add(new ErroParametro("situacao", "deve ser RASCUNHO, ATIVO ou INATIVO"));
            return null;
        }
    }

    String idModelo(String valor, boolean obrigatorio) {
        if (ausente(valor)) {
            if (obrigatorio) {
                erros.add(new ErroParametro("idModelo", "é obrigatório"));
            }
            return null;
        }
        if (!ID_MODELO.matcher(valor).matches()) {
            erros.add(new ErroParametro("idModelo", "deve ter de 1 a 10 caracteres entre A-Z, 0-9 e _"));
            return null;
        }
        return valor;
    }

    Integer versao(String valor, boolean obrigatorio) {
        if (ausente(valor)) {
            if (obrigatorio) {
                erros.add(new ErroParametro("versao", "é obrigatória"));
            }
            return null;
        }
        return inteiro("versao", valor, 1, 999, null, "deve ser um inteiro de 1 a 999");
    }

    int page(String valor) {
        return inteiro("page", valor, 1, Integer.MAX_VALUE, 1, "deve ser um inteiro maior ou igual a 1");
    }

    int size(String valor) {
        return inteiro("size", valor, 1, PageRequest.TAMANHO_MAXIMO, PageRequest.TAMANHO_PADRAO,
                "deve ser um inteiro de 1 a " + PageRequest.TAMANHO_MAXIMO);
    }

    private Integer inteiro(String parametro, String valor, int minimo, int maximo, Integer padrao,
            String mensagem) {
        if (ausente(valor)) {
            return padrao;
        }
        if (INTEIRO.matcher(valor).matches() && dentroDaFaixa(valor, minimo, maximo)) {
            return Integer.parseInt(valor);
        }
        erros.add(new ErroParametro(parametro, mensagem));
        return padrao;
    }

    /** Valor já validado como só dígitos; o que estoura int fica fora da faixa. */
    private static boolean dentroDaFaixa(String digitos, int minimo, int maximo) {
        try {
            int numero = Integer.parseInt(digitos);
            return numero >= minimo && numero <= maximo;
        } catch (NumberFormatException e) {
            return false;
        }
    }

    List<ErroParametro> erros() {
        return erros;
    }
}

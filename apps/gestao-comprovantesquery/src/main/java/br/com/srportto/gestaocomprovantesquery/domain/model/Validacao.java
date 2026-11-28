package br.com.srportto.gestaocomprovantesquery.domain.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** Converte parâmetros em texto para tipos válidos, acumulando todos os erros em vez de parar no primeiro. */
final class Validacao {

    /** Mesmo pattern do contrato (IdModelo); o valor é usado como veio, sem strip. */
    private static final Pattern ID_MODELO = Pattern.compile("^[A-Z0-9_]{1,10}$");

    /** Só dígitos ASCII: recusa sinal ("+5"), espaço e dígitos de outros alfabetos que o parseInt aceitaria. */
    private static final Pattern INTEIRO = Pattern.compile("^[0-9]+$");

    private final List<ErroParametro> erros = new ArrayList<>();

    private static boolean ausente(String valor) {
        return valor == null || valor.isBlank();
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

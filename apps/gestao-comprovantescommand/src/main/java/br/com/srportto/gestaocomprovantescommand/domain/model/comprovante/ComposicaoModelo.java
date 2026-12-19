package br.com.srportto.gestaocomprovantescommand.domain.model.comprovante;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.PosicaoIndexador;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * Composição do modelo para emissão de comprovante: os campos dos templates estrutural e variável, com o tipo de dado,
 * a obrigatoriedade e a posição de indexador (quando houver). Serve para validar os {@code valores} recebidos (task 4.2)
 * e para desnormalizar os {@code indexadores} na forma de texto (task 4.1, design D3).
 *
 * <p>Campo presente nos dois templates tem a associação estrutural como governante (o exemplo {@code comppix-minimo}
 * do contrato trata {@code data_hora_transacao} como obrigatório, e é ela que o estrutural exige).
 */
public final class ComposicaoModelo {

    /** Um campo da composição, já com a regra de emissão resolvida. */
    record CampoComposicao(String nome, TipoDado tipoDado, boolean obrigatorio, PosicaoIndexador posicaoIndexador) {
    }

    private final Map<String, CampoComposicao> camposPorNome;

    private ComposicaoModelo(Map<String, CampoComposicao> camposPorNome) {
        // LinkedHashMap imutável: a ordem dos templates guia a ordem dos erros e dos indexadores
        this.camposPorNome = Collections.unmodifiableMap(new LinkedHashMap<>(camposPorNome));
    }

    /** Monta a composição a partir dos dois templates do modelo e dos campos correspondentes. */
    public static ComposicaoModelo de(TemplateEstrutural estrutural, TemplateVariavel variavel,
            Map<IdCampo, Campo> campos) {
        var porNome = new LinkedHashMap<String, CampoComposicao>();
        for (AssociacaoEstrutural associacao : estrutural.campos()) {
            porNome.put(nomeDe(associacao.idCampo(), campos),
                    new CampoComposicao(nomeDe(associacao.idCampo(), campos),
                            tipoDe(associacao.idCampo(), campos), !associacao.aceitaNuloVazio(),
                            associacao.posicaoIndexador()));
        }
        // o estrutural governa: campo que já veio dele não é refeito pela variável
        for (var associacao : variavel.campos()) {
            String nome = nomeDe(associacao.idCampo(), campos);
            porNome.putIfAbsent(nome, new CampoComposicao(nome, tipoDe(associacao.idCampo(), campos),
                    !associacao.aceitaNuloVazio(), null));
        }
        return new ComposicaoModelo(porNome);
    }

    /**
     * Valida os valores recebidos contra a composição, acumulando TODOS os erros em {@code validacao} (não para no
     * primeiro): campo desconhecido, obrigatório ausente, tipo incompatível e indexador vazio/em branco. Devolve o mapa
     * aceito, na forma de emissão (quem chama decide o que fazer com os erros via {@link Validacao#confirmar()}).
     */
    public Map<String, Object> aceitar(Validacao validacao, Map<String, Object> valores) {
        var aceitos = new LinkedHashMap<String, Object>();
        // primeiro os campos enviados que não existem na composição
        for (var entrada : valores.entrySet()) {
            if (!camposPorNome.containsKey(entrada.getKey())) {
                validacao.erro("valores." + entrada.getKey(), "campo não pertence à composição do modelo");
            }
        }
        // depois, campo a campo da composição, na ordem dos templates
        for (var campo : camposPorNome.values()) {
            String parametro = "valores." + campo.nome();
            if (!valores.containsKey(campo.nome())) {
                if (campo.obrigatorio()) {
                    validacao.erro(parametro, "é obrigatório");
                }
                continue;
            }
            Object valor = valores.get(campo.nome());
            if (valor == null) {
                if (campo.obrigatorio()) {
                    validacao.erro(parametro, "é obrigatório");
                } else {
                    aceitos.put(campo.nome(), null);
                }
                continue;
            }
            if (valor instanceof String texto && texto.isBlank()) {
                if (campo.posicaoIndexador() != null) {
                    validacao.erro(parametro, "não pode ser vazio nem em branco por ser indexador");
                    continue;
                }
                // vazio ou só espaços conta como ausente em campo obrigatório, de qualquer tipo (D2)
                if (campo.obrigatorio()) {
                    validacao.erro(parametro, "é obrigatório");
                    continue;
                }
            }
            if (valor instanceof String texto && contemNaoArmazenavel(texto)) {
                validacao.erro(parametro, "contém caractere que não pode ser armazenado (nulo ou Unicode inválido)");
                continue;
            }
            if (!FormatoValor.aceita(campo.tipoDado(), valor)) {
                validacao.erro(parametro, FormatoValor.esperado(campo.tipoDado()));
                continue;
            }
            aceitos.put(campo.nome(), valor);
        }
        return aceitos;
    }

    /**
     * Desnormaliza os indexadores (design D3): posição do template estrutural como chave ({@code "1"} a {@code "5"})
     * e o valor do campo SEMPRE na forma de texto (Q1): TEXTO/DATA/DATA_HORA/UUID/DECIMAL como vieram, INTEIRO como
     * texto, BOOLEANO como {@code "true"}/{@code "false"}.
     */
    public Map<String, String> indexadores(Map<String, Object> valoresAceitos) {
        var indexadores = new LinkedHashMap<String, String>();
        for (var campo : camposPorNome.values()) {
            if (campo.posicaoIndexador() == null) {
                continue;
            }
            Object valor = valoresAceitos.get(campo.nome());
            if (valor != null) {
                indexadores.put(String.valueOf(campo.posicaoIndexador().valor()), textoDe(valor));
            }
        }
        return indexadores;
    }

    // ------------------------------------------------------------ regras de tipo (Q1)

    /**
     * Texto que o PostgreSQL não guarda com fidelidade (D3): U+0000 (o jsonb recusa) e surrogate sem par (vira "?" na
     * conversão para UTF-8). Quebra de linha e par de surrogates válido são texto legítimo.
     */
    private static boolean contemNaoArmazenavel(String texto) {
        for (int i = 0; i < texto.length(); i++) {
            char caractere = texto.charAt(i);
            if (caractere == 0) {
                return true;
            }
            if (Character.isHighSurrogate(caractere)) {
                if (i + 1 < texto.length() && Character.isLowSurrogate(texto.charAt(i + 1))) {
                    i++;
                    continue;
                }
                return true;
            }
            if (Character.isLowSurrogate(caractere)) {
                return true;
            }
        }
        return false;
    }

    /** A forma de texto do valor no indexador (D3). */
    private static String textoDe(Object valor) {
        if (valor instanceof String texto) {
            return texto;
        }
        if (valor instanceof Boolean booleano) {
            return booleano.toString();
        }
        return String.valueOf(valor);
    }

    private static String nomeDe(IdCampo idCampo, Map<IdCampo, Campo> campos) {
        return campo(idCampo, campos).nomeCampo().valor();
    }

    private static TipoDado tipoDe(IdCampo idCampo, Map<IdCampo, Campo> campos) {
        return campo(idCampo, campos).tipoDado();
    }

    private static Campo campo(IdCampo idCampo, Map<IdCampo, Campo> campos) {
        Campo campo = Objects.requireNonNull(campos.get(idCampo),
                "campo " + idCampo + " da associação do modelo não foi carregado");
        return campo;
    }
}
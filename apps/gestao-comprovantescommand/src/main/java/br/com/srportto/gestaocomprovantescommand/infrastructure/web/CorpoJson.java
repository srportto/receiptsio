package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import java.util.stream.Collectors;
import java.util.function.Consumer;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.Alteracao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Leitura estrita do corpo JSON, com todos os erros de formato juntos (o binding direto do Jackson para no primeiro):
 * propriedade desconhecida (inclusive {@code situacao} e snake_case) e tipo errado viram itens de {@code errors[]}
 * com o caminho da propriedade ({@code campos[2].ordem}). Valores e obrigatoriedade ficam com o domínio.
 *
 * <p>Ausente e {@code null} ficam distintos onde importa: {@link #alteracao} devolve {@link Alteracao.Mantem} para
 * ausente e {@code Define(null)} para nulo (JSON Merge Patch).
 */
final class CorpoJson {

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final JsonNode objeto;
    private final String prefixo;
    private final List<ErroValidacao> erros;

    private CorpoJson(JsonNode objeto, String prefixo, List<ErroValidacao> erros) {
        this.objeto = objeto;
        this.prefixo = prefixo;
        this.erros = erros;
    }

    /** Corpo raiz: precisa ser objeto e só ter as propriedades do contrato. */
    static CorpoJson de(JsonNode corpo, Set<String> permitidas) {
        if (corpo == null || !corpo.isObject()) {
            throw new EntradaInvalidaException(List.of(new ErroValidacao("corpo", "deve ser um objeto JSON")));
        }
        var leitor = new CorpoJson(corpo, "", new ArrayList<>());
        leitor.recusarDesconhecidas(permitidas);
        return leitor;
    }

    private void recusarDesconhecidas(Set<String> permitidas) {
        for (Map.Entry<String, JsonNode> propriedade : objeto.properties()) {
            if (!permitidas.contains(propriedade.getKey())) {
                erro(propriedade.getKey(), "propriedade desconhecida");
            }
        }
    }

    /** Corpo opcional: ausente equivale a {@code {}} (o clone herda a descrição da origem). Presente, vale como {@link #de}. */
    static CorpoJson opcional(JsonNode corpo, Set<String> permitidas) {
        return de(corpo == null ? JSON.createObjectNode() : corpo, permitidas);
    }

    boolean vazio() {
        return objeto.isEmpty();
    }

    String texto(String nome) {
        JsonNode valor = objeto.get(nome);
        if (valor == null || valor.isNull()) {
            return null;
        }
        if (!valor.isString()) {
            erro(nome, "deve ser texto");
            return null;
        }
        return valor.asString();
    }

    /**
     * Propriedade que, quando presente, não pode ser nula. {@link #texto} devolve nulo tanto para ausente quanto para nulo,
     * então a presença é conferida aqui, na borda: um {@code null} explícito nunca pode virar "sem valor" em silêncio.
     */
    void recusarNula(String nome) {
        JsonNode valor = objeto.get(nome);
        if (valor != null && valor.isNull()) {
            erro(nome, "não pode ser nulo; omita a propriedade para não informar");
        }
    }

    Integer inteiro(String nome) {
        JsonNode valor = objeto.get(nome);
        if (valor == null || valor.isNull()) {
            return null;
        }
        if (!valor.isIntegralNumber() || !valor.canConvertToInt()) {
            erro(nome, "deve ser um número inteiro");
            return null;
        }
        return valor.intValue();
    }

    Long longo(String nome) {
        JsonNode valor = objeto.get(nome);
        if (valor == null || valor.isNull()) {
            return null;
        }
        if (!valor.isIntegralNumber() || !valor.canConvertToLong()) {
            erro(nome, "deve ser um número inteiro");
            return null;
        }
        return valor.longValue();
    }

    Boolean booleano(String nome) {
        JsonNode valor = objeto.get(nome);
        if (valor == null || valor.isNull()) {
            return null;
        }
        if (!valor.isBoolean()) {
            erro(nome, "deve ser true ou false");
            return null;
        }
        return valor.booleanValue();
    }

    /**
     * Valores do comprovante (POST /comprovantes): objeto com cada campo como texto, número, true/false ou null —
     * objeto ou lista dentro de um campo não é forma de valor na linha de comunicação (schema ValorComprovante).
     * Ausente é recusa de formato; a composição do modelo (campo pertence, tipo, obrigatoriedade, indexador) fica com
     * o domínio, que acumula os erros.
     */
    Map<String, Object> valores(String nome) {
        JsonNode valor = objeto.get(nome);
        if (valor == null || valor.isNull()) {
            erro(nome, "é obrigatório");
            return Map.of();
        }
        if (!valor.isObject()) {
            erro(nome, "deve ser um objeto JSON de valores");
            return Map.of();
        }
        var valores = new LinkedHashMap<String, Object>();
        for (var entrada : valor.properties()) {
            JsonNode item = entrada.getValue();
            if (item.isNull()) {
                valores.put(entrada.getKey(), null);
            } else if (item.isString()) {
                valores.put(entrada.getKey(), item.asString());
            } else if (item.isBoolean()) {
                valores.put(entrada.getKey(), item.booleanValue());
            } else if (item.isNumber()) {
                valores.put(entrada.getKey(), item.numberValue());
            } else {
                erro(nome + "." + entrada.getKey(), "deve ser texto, número, true/false ou null");
            }
        }
        return valores;
    }

    /** Propriedade de merge patch: ausente = mantém; null = define nulo; texto = define o texto. */
    Alteracao<String> alteracao(String nome) {
        if (!objeto.has(nome)) {
            return Alteracao.mantem();
        }
        JsonNode valor = objeto.get(nome);
        if (valor.isNull()) {
            return Alteracao.define(null);
        }
        if (!valor.isString()) {
            erro(nome, "deve ser texto ou null");
            return Alteracao.mantem();
        }
        return Alteracao.define(valor.asString());
    }

    /** Lista de objetos; cada item é lido com o caminho {@code nome[i].}. Ausente ou nula: {@code null}. */
    List<CorpoJson> lista(String nome, Set<String> permitidasNosItens) {
        JsonNode valor = objeto.get(nome);
        if (valor == null || valor.isNull()) {
            return null;
        }
        if (!valor.isArray()) {
            erro(nome, "deve ser uma lista");
            return null;
        }
        var itens = new ArrayList<CorpoJson>();
        for (int i = 0; i < valor.size(); i++) {
            String caminho = prefixo + nome + "[" + i + "]";
            JsonNode item = valor.get(i);
            if (item == null || !item.isObject()) {
                erros.add(new ErroValidacao(caminho, "deve ser um objeto JSON"));
                continue;
            }
            var leitor = new CorpoJson(item, caminho + ".", erros);
            leitor.recusarDesconhecidas(permitidasNosItens);
            itens.add(leitor);
        }
        return itens;
    }

    /**
     * Sem erro de formato, não faz nada: o caso de uso valida o domínio. Com erro de formato, roda também a validação
     * de domínio dos valores conhecidos e lança um único 400 com todos os erros (spec: "todos os erros de uma
     * requisição"), sem chegar ao caso de uso nem ao banco. Parâmetro já apontado pelo formato (tipo errado) não é
     * repetido pelo domínio.
     */
    void confirmar(Consumer<Validacao> validacaoDoDominio) {
        if (erros.isEmpty()) {
            return;
        }
        var dominio = new Validacao();
        validacaoDoDominio.accept(dominio);
        Set<String> apontados = erros.stream().map(ErroValidacao::parametro).collect(Collectors.toCollection(java.util.HashSet::new));
        if (!objeto.isEmpty()) {
            // o corpo trouxe propriedades (só que desconhecidas ou com tipo errado): "ao menos uma propriedade"
            // do merge patch seria ruído além dos erros que já apontam cada uma
            apontados.add("corpo");
        }
        var todos = new ArrayList<ErroValidacao>(dominio.erros().stream()
                .filter(erro -> !apontados.contains(erro.parametro())).toList());
        todos.addAll(erros);
        throw new EntradaInvalidaException(todos);
    }

    /** Validação de domínio do header Idempotency-Key (a rota não importa para o formato). */
    static void validarChave(Validacao validacao, String chave) {
        validacao.valor("Idempotency-Key", () -> new ChaveIdempotencia("validacao", chave));
    }

    private void erro(String nome, String mensagem) {
        erros.add(new ErroValidacao(prefixo + nome, mensagem));
    }
}

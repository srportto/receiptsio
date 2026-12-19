package br.com.srportto.gestaocomprovantesquery.domain.model;

import br.com.srportto.gestaocomprovantesquery.domain.exception.ParametrosInvalidosException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Consulta da listagem de comprovantes: filtros opcionais por posição de indexador (nulo na posição = não
 * restringe) combinados por E, a página pedida e os nomes de parâmetros de consulta fora do contrato (entrada
 * estrita). Nasce validada: {@link #de} acumula todos os erros e os lança juntos.
 *
 * @param indexadores cinco posições, na ordem do indexador 1 ao 5; cada uma com o valor do filtro ou null
 */
public record ConsultaComprovantes(List<String> indexadores, PageRequest pagina) {

    public ConsultaComprovantes {
        // Cópia imutável preservando os nulos: posição sem filtro é null na lista (List.copyOf rejeitaria)
        indexadores = Collections.unmodifiableList(new ArrayList<>(indexadores));
    }

    public static ConsultaComprovantes de(String indexador1, String indexador2, String indexador3,
            String indexador4, String indexador5, String page, String size, List<String> desconhecidos,
            List<String> repetidos) {
        var validacao = new Validacao();
        // Desconhecidos e repetidos primeiro: são erros da própria requisição, antes do conteúdo dos filtros
        desconhecidos.forEach(validacao::desconhecido);
        repetidos.forEach(validacao::repetido);
        // Parâmetro repetido gera só o erro de repetição: o valor juntado por vírgula não é conferido
        var indexadores = new ArrayList<String>(5);
        indexadores.add(validacao.indexador(1, repetidos.contains("indexador1") ? null : indexador1));
        indexadores.add(validacao.indexador(2, repetidos.contains("indexador2") ? null : indexador2));
        indexadores.add(validacao.indexador(3, repetidos.contains("indexador3") ? null : indexador3));
        indexadores.add(validacao.indexador(4, repetidos.contains("indexador4") ? null : indexador4));
        indexadores.add(validacao.indexador(5, repetidos.contains("indexador5") ? null : indexador5));
        int pageValida = validacao.page(repetidos.contains("page") ? null : page);
        int sizeValido = validacao.size(repetidos.contains("size") ? null : size);
        if (!validacao.erros().isEmpty()) {
            throw new ParametrosInvalidosException(validacao.erros());
        }
        return new ConsultaComprovantes(indexadores, new PageRequest(pageValida, sizeValido));
    }
}
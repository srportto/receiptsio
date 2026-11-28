package br.com.srportto.gestaocomprovantescommand.domain.model.validacao;

/** Um erro de entrada: {@code parametro} é o header, o parâmetro de path ou o caminho no corpo (contrato: errors[]). */
public record ErroValidacao(String parametro, String mensagem) {
}

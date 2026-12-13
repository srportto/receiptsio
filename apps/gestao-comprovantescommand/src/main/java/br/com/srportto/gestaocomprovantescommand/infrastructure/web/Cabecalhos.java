package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import java.util.List;
import java.util.regex.Pattern;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

/** ETag/If-Match, parâmetros de path numéricos e a resposta de criação (inclusive no replay). */
final class Cabecalhos {

    static final String MERGE_PATCH_JSON = "application/merge-patch+json";

    /** Só ETag forte de um valor: {@code "3"}. {@code *}, lista e ETag fraco são recusados (400). */
    private static final Pattern ETAG_FORTE = Pattern.compile("\"([0-9]{1,18})\"");

    private Cabecalhos() {
    }

    static String etag(long versaoControle) {
        return "\"" + versaoControle + "\"";
    }

    /** Versão pedida no If-Match: ausente → 428; fora do formato → 400 apontando o header. */
    static long versaoDoIfMatch(String ifMatch) {
        if (ifMatch == null || ifMatch.isBlank()) {
            throw new IfMatchAusenteException();
        }
        var casamento = ETAG_FORTE.matcher(ifMatch.strip());
        if (!casamento.matches()) {
            throw new EntradaInvalidaException(List.of(new ErroValidacao("If-Match",
                    "deve ser um único ETag forte, como \"3\" (sem * e sem lista)")));
        }
        return Long.parseLong(casamento.group(1));
    }

    static long numeroDoPath(String nome, String valor) {
        try {
            return Long.parseLong(valor);
        } catch (NumberFormatException e) {
            throw new EntradaInvalidaException(List.of(new ErroValidacao(nome, "deve ser um número inteiro")));
        }
    }

    static int inteiroDoPath(String nome, String valor) {
        long numero = numeroDoPath(nome, valor);
        if (numero < Integer.MIN_VALUE || numero > Integer.MAX_VALUE) {
            throw new EntradaInvalidaException(List.of(new ErroValidacao(nome, "deve ser um número inteiro")));
        }
        return (int) numero;
    }

    /** Resposta de criação ou publicação exatamente como gravada (o replay devolve o mesmo status, Location, ETag e corpo). */
    static ResponseEntity<String> criacao(RespostaCriacao resposta) {
        var construtor = ResponseEntity.status(resposta.status()).contentType(MediaType.APPLICATION_JSON);
        // a publicação responde 200 sem Location: só criação (201) traz o header
        if (resposta.location() != null) {
            construtor.header(HttpHeaders.LOCATION, resposta.location());
        }
        if (resposta.etag() != null) {
            construtor.header(HttpHeaders.ETAG, resposta.etag());
        }
        return construtor.body(resposta.corpo());
    }

    static <T> ResponseEntity<T> comEtag(long versaoControle, T corpo) {
        return ResponseEntity.ok().header(HttpHeaders.ETAG, etag(versaoControle)).body(corpo);
    }
}

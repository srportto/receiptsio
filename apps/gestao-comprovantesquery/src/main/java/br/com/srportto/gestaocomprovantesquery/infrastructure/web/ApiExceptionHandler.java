package br.com.srportto.gestaocomprovantesquery.infrastructure.web;

import br.com.srportto.gestaocomprovantesquery.domain.exception.CatalogoIndisponivelException;
import br.com.srportto.gestaocomprovantesquery.domain.exception.ModeloNaoEncontradoException;
import br.com.srportto.gestaocomprovantesquery.domain.exception.ParametrosInvalidosException;
import br.com.srportto.gestaocomprovantesquery.domain.exception.TemplateNaoEncontradoException;
import java.nio.charset.CharacterCodingException;
import org.apache.tomcat.util.http.InvalidParameterException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.util.DisconnectedClientHelper;

/**
 * Ponto central de erro HTTP (RFC 9457 Problem Details). Estender {@link ResponseEntityExceptionHandler} cobre 405,
 * 404 de rota e demais erros do Spring MVC no mesmo formato.
 *
 * <p>Nenhuma resposta traz SQL, nome de tabela, pilha ou credencial: a causa vai só para o log.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Segundos sugeridos ao cliente antes de tentar de novo quando o catálogo está indisponível. */
    static final String TENTAR_EM_SEGUNDOS = "5";

    @ExceptionHandler(ParametrosInvalidosException.class)
    public ProblemDetail parametrosInvalidos(ParametrosInvalidosException erro) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, erro.getMessage());
        problema.setTitle("Requisição inválida");
        problema.setProperty("errors", erro.erros());
        return problema;
    }

    /**
     * O Tomcat lança esta exceção ao ler os parâmetros da query: codificação inválida (causa
     * {@link CharacterCodingException}) ou excesso de parâmetros. O erro é do cliente, então é 400 sem ERROR no log.
     * O texto da exceção pode trazer o valor do parâmetro, por isso não vai para o log.
     */
    @ExceptionHandler(InvalidParameterException.class)
    public ProblemDetail parametrosIlegiveis(InvalidParameterException erro) {
        LOG.debug("Parâmetros de consulta recusados pelo container (400)");
        String detalhe = erro.getCause() instanceof CharacterCodingException
                ? "A codificação dos parâmetros de consulta é inválida (esperado UTF-8)."
                : "Os parâmetros da requisição não puderam ser lidos.";
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.BAD_REQUEST, detalhe);
        problema.setTitle("Requisição inválida");
        return problema;
    }

    @ExceptionHandler(ModeloNaoEncontradoException.class)
    public ProblemDetail naoEncontrado(ModeloNaoEncontradoException erro) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, erro.getMessage());
        problema.setTitle("Modelo não encontrado");
        return problema;
    }

    @ExceptionHandler(TemplateNaoEncontradoException.class)
    public ProblemDetail templateNaoEncontrado(TemplateNaoEncontradoException erro) {
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.NOT_FOUND, erro.getMessage());
        problema.setTitle("Template não encontrado");
        return problema;
    }

    @ExceptionHandler(CatalogoIndisponivelException.class)
    public ResponseEntity<ProblemDetail> indisponivel(CatalogoIndisponivelException erro) {
        // a causa mais específica (ex.: "Connection refused", SQLSTATE do driver) diz o porquê; o embrulho do pool não
        LOG.warn("Catálogo indisponível: {}", NestedExceptionUtils.getMostSpecificCause(erro).toString());
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.SERVICE_UNAVAILABLE,
                "Catálogo temporariamente indisponível. Tente novamente em instantes.");
        problema.setTitle("Serviço indisponível");
        return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                .header(HttpHeaders.RETRY_AFTER, TENTAR_EM_SEGUNDOS)
                .body(problema);
    }

    /**
     * Falha não prevista (inclui credencial do banco recusada, que é erro de configuração): detalhe genérico para o
     * cliente, causa completa no log. Cliente que desconectou não é falha do servidor: sem ERROR e sem corpo, porque
     * não há para quem escrever (devolver null encerra a requisição sem tentar escrever).
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> inesperado(Exception erro) {
        if (DisconnectedClientHelper.isClientDisconnectedException(erro)) {
            LOG.debug("Cliente desconectou antes da resposta: {}", erro.toString());
            return null;
        }
        LOG.error("Falha inesperada; causa mais específica: {}",
                NestedExceptionUtils.getMostSpecificCause(erro).toString(), erro);
        var problema = ProblemDetail.forStatusAndDetail(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno");
        problema.setTitle("Erro interno");
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).body(problema);
    }
}

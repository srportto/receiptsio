package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.exception.CampoJaExisteException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ChaveIdempotenciaEmUsoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ConflitoNoBancoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloAmbiguoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloJaExisteException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloNaoAtivoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ChaveIdempotenciaReutilizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ConflitoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ModeloPublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.PrecondicaoNaoAtendidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ReferenciaInexistenteException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.TemplatePublicadoException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.VersaoDesatualizadaException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import java.net.ConnectException;
import java.sql.SQLException;
import java.sql.SQLTransientException;
import java.util.List;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.dao.TransientDataAccessException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.transaction.TransactionTimedOutException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;
import org.springframework.web.util.DisconnectedClientHelper;

/**
 * Ponto central de erro HTTP (RFC 9457 Problem Details, design D9). Estender {@link ResponseEntityExceptionHandler}
 * cobre 404 de rota, 405, 415 e demais erros do Spring MVC no mesmo formato.
 *
 * <p>Nenhuma resposta traz SQL, tabela, constraint, pilha ou credencial: a causa mais específica vai só para o log.
 */
@RestControllerAdvice
public class ApiExceptionHandler extends ResponseEntityExceptionHandler {

    private static final Logger LOG = LoggerFactory.getLogger(ApiExceptionHandler.class);

    /** Segundos sugeridos antes de repetir quando o banco está indisponível ou ocupado. */
    static final String TENTAR_EM_SEGUNDOS = "2";

    /**
     * SQLSTATE que indicam indisponibilidade passageira (503): lock_timeout (55P03), statement_timeout (57014),
     * deadlock (40P01) e falha de serialização (40001). Classes inteiras: 08 (conexão) e 53 (recursos do servidor).
     */
    private static final Set<String> SQLSTATE_INDISPONIVEL = Set.of("55P03", "57014", "40P01", "40001");
    private static final Set<String> CLASSES_INDISPONIVEL = Set.of("08", "53");
    /** Classe 28: credencial recusada. É erro de configuração (500), não algo que um retry resolva. */
    private static final String CLASSE_CREDENCIAL = "28";

    @ExceptionHandler(EntradaInvalidaException.class)
    public ProblemDetail entradaInvalida(EntradaInvalidaException erro) {
        return comErros(HttpStatus.BAD_REQUEST, "Requisição inválida", "Um ou mais parâmetros são inválidos.",
                erro.erros());
    }

    @ExceptionHandler(CorpoExcedidoException.class)
    public ProblemDetail corpoExcedido(CorpoExcedidoException erro) {
        return problema(HttpStatus.CONTENT_TOO_LARGE, "Corpo grande demais", erro.getMessage());
    }

    @ExceptionHandler(IfMatchAusenteException.class)
    public ProblemDetail ifMatchAusente(IfMatchAusenteException erro) {
        return problema(HttpStatus.PRECONDITION_REQUIRED, "If-Match obrigatório", erro.getMessage());
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    public ProblemDetail naoEncontrado(RecursoNaoEncontradoException erro) {
        return problema(HttpStatus.NOT_FOUND, "Recurso não encontrado", erro.getMessage());
    }

    @ExceptionHandler(PrecondicaoNaoAtendidaException.class)
    public ProblemDetail preCondicaoNaoAtendida(PrecondicaoNaoAtendidaException erro) {
        return comErros(HttpStatus.UNPROCESSABLE_CONTENT, "Pré-condição não atendida",
                "Um ou mais pré-requisitos da operação não são atendidos.", erro.erros());
    }

    @ExceptionHandler(ReferenciaInexistenteException.class)
    public ProblemDetail referenciaInexistente(ReferenciaInexistenteException erro) {
        return comErros(HttpStatus.UNPROCESSABLE_CONTENT, "Referência inexistente",
                "Um ou mais recursos referenciados não existem.", erro.erros());
    }

    @ExceptionHandler(ChaveIdempotenciaReutilizadaException.class)
    public ProblemDetail chaveReutilizada(ChaveIdempotenciaReutilizadaException erro) {
        return problema(HttpStatus.UNPROCESSABLE_CONTENT, "Idempotency-Key reutilizada", erro.getMessage());
    }

    @ExceptionHandler(VersaoDesatualizadaException.class)
    public ProblemDetail versaoDesatualizada(VersaoDesatualizadaException erro) {
        return problema(HttpStatus.PRECONDITION_FAILED, "Versão desatualizada",
                "O recurso foi alterado por outra requisição; consulte novamente e reaplique a alteração.");
    }

    @ExceptionHandler(ConflitoException.class)
    public ProblemDetail conflito(ConflitoException erro) {
        String titulo = switch (erro) {
            case ModeloPublicadoException e -> "Modelo publicado é imutável";
            case TemplatePublicadoException e -> "Template publicado é imutável";
            case ChaveIdempotenciaEmUsoException e -> "Requisição em processamento";
            case ModeloNaoAtivoException e -> "Modelo não disponível para emissão";
            case ModeloAmbiguoException e -> "Modelo com campos ambíguos";
            case ModeloJaExisteException e -> "Modelo já existe";
            case CampoJaExisteException e -> "Campo já existe";
            case ConflitoNoBancoException e -> "Conflito com o estado atual";
        };
        return problema(HttpStatus.CONFLICT, titulo, erro.getMessage());
    }

    /**
     * Corpo ilegível: se a causa é o limite do corpo, 413; senão 400 apontando o corpo (JSON malformado, chave
     * repetida, corpo ausente). A mensagem do parser não é repetida ao cliente.
     */
    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(HttpMessageNotReadableException erro,
            HttpHeaders headers, HttpStatusCode status, WebRequest requisicao) {
        for (Throwable causa = erro.getCause(); causa != null; causa = causa.getCause()) {
            if (causa instanceof CorpoExcedidoException excedido) {
                return handleExceptionInternal(erro, corpoExcedido(excedido), headers,
                        HttpStatus.CONTENT_TOO_LARGE, requisicao);
            }
        }
        var problema = comErros(HttpStatus.BAD_REQUEST, "Requisição inválida", "Um ou mais parâmetros são inválidos.",
                List.of(new ErroValidacao("corpo", "JSON ausente ou malformado")));
        return handleExceptionInternal(erro, problema, headers, HttpStatus.BAD_REQUEST, requisicao);
    }

    /**
     * O que não é regra de negócio: banco indisponível ou ocupado → 503 com Retry-After (o cliente repete com a
     * mesma Idempotency-Key ou If-Match); credencial recusada e o resto → 500 genérico com ERROR no log. Cliente que
     * desconectou não é falha do servidor: sem ERROR e sem corpo.
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ProblemDetail> inesperado(Exception erro) {
        if (DisconnectedClientHelper.isClientDisconnectedException(erro)) {
            LOG.debug("Cliente desconectou antes da resposta: {}", erro.toString());
            return null;
        }
        String causa = causaMaisEspecifica(erro);
        if (indisponibilidade(erro)) {
            LOG.warn("Catálogo indisponível; causa mais específica: {}", causa);
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .header(HttpHeaders.RETRY_AFTER, TENTAR_EM_SEGUNDOS)
                    .body(problema(HttpStatus.SERVICE_UNAVAILABLE, "Serviço indisponível",
                            "Catálogo temporariamente indisponível. Tente novamente em instantes."));
        }
        LOG.error("Falha inesperada; causa mais específica: {}", causa, erro);
        return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                .body(problema(HttpStatus.INTERNAL_SERVER_ERROR, "Erro interno", "Ocorreu um erro inesperado."));
    }

    /** Percorre a cadeia de causas; credencial recusada decide por 500 mesmo embrulhada em erro de conexão. */
    static boolean indisponibilidade(Throwable erro) {
        boolean indisponivel = false;
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof SQLException sql && sql.getSQLState() != null) {
                String estado = sql.getSQLState();
                if (estado.startsWith(CLASSE_CREDENCIAL)) {
                    return false;
                }
                if (SQLSTATE_INDISPONIVEL.contains(estado)
                        || CLASSES_INDISPONIVEL.contains(estado.substring(0, Math.min(2, estado.length())))) {
                    indisponivel = true;
                }
            }
            // conexão morta: o rollback também falha e o Spring lança a falha do rollback ("Connection is closed",
            // sem SQLSTATE), guardando a falha original (I/O, 08006) em getApplicationException
            if (causa instanceof TransactionSystemException rollback && rollback.getApplicationException() != null
                    && indisponibilidade(rollback.getApplicationException())) {
                indisponivel = true;
            }
            if (causa instanceof SQLTransientException || causa instanceof TransientDataAccessException
                    || causa instanceof CannotCreateTransactionException || causa instanceof ConnectException
                    || causa instanceof TransactionTimedOutException) {
                indisponivel = true;
            }
        }
        return indisponivel;
    }

    /** A causa mais específica; com rollback falho, a da falha original (a que explica o problema). */
    private static String causaMaisEspecifica(Throwable erro) {
        for (Throwable causa = erro; causa != null; causa = causa.getCause()) {
            if (causa instanceof TransactionSystemException rollback && rollback.getApplicationException() != null) {
                return NestedExceptionUtils.getMostSpecificCause(rollback.getApplicationException())
                        + " (rollback também falhou: " + NestedExceptionUtils.getMostSpecificCause(erro) + ")";
            }
        }
        return NestedExceptionUtils.getMostSpecificCause(erro).toString();
    }

    private static ProblemDetail problema(HttpStatus status, String titulo, String detalhe) {
        var problema = ProblemDetail.forStatusAndDetail(status, detalhe);
        problema.setTitle(titulo);
        return problema;
    }

    private static ProblemDetail comErros(HttpStatus status, String titulo, String detalhe,
            List<ErroValidacao> erros) {
        var problema = problema(status, titulo, detalhe);
        problema.setProperty("errors", erros);
        return problema;
    }
}

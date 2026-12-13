package br.com.srportto.gestaocomprovantescommand.domain.exception;

/**
 * Supertipo selado das exceções de domínio: o tratador central e a tradução de erros do banco reconhecem a família
 * pelo tipo (não pelo nome do pacote), e o compilador acusa exceção nova sem mapeamento num switch exaustivo.
 */
public abstract sealed class ExcecaoDeDominio extends RuntimeException
        permits ValorInvalidoException, EntradaInvalidaException, RecursoNaoEncontradoException,
        ReferenciaInexistenteException, ChaveIdempotenciaReutilizadaException, VersaoDesatualizadaException,
        PrecondicaoNaoAtendidaException, ConflitoException {

    protected ExcecaoDeDominio(String mensagem) {
        super(mensagem);
    }
}

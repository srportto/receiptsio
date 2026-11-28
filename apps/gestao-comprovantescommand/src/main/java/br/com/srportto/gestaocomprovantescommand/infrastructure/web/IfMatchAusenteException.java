package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

/** Alteração sem If-Match (428): conceito HTTP, por isso fica na borda web e não no domínio. */
class IfMatchAusenteException extends RuntimeException {

    IfMatchAusenteException() {
        super("Envie o header If-Match com o ETag atual do recurso");
    }
}

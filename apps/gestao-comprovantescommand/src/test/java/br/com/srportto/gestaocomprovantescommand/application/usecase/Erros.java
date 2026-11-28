package br.com.srportto.gestaocomprovantescommand.application.usecase;

import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ReferenciaInexistenteException;
import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.ErroValidacao;
import java.util.List;
import org.junit.jupiter.api.function.Executable;

/** Parâmetros apontados pelos erros (400 e 422), para as asserções dos casos de uso. */
final class Erros {

    private Erros() {
    }

    static List<String> de400(Executable chamada) {
        return assertThrows(EntradaInvalidaException.class, chamada).erros().stream()
                .map(ErroValidacao::parametro).toList();
    }

    static List<String> de422(Executable chamada) {
        return assertThrows(ReferenciaInexistenteException.class, chamada).erros().stream()
                .map(ErroValidacao::parametro).toList();
    }
}

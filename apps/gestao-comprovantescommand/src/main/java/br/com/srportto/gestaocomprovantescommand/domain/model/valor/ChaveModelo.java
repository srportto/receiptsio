package br.com.srportto.gestaocomprovantescommand.domain.model.valor;

import br.com.srportto.gestaocomprovantescommand.domain.model.validacao.Validacao;
import java.util.Objects;

/** Chave natural do modelo: idModelo + versão. */
public record ChaveModelo(IdModelo idModelo, Versao versao) {

    public ChaveModelo {
        Objects.requireNonNull(idModelo, "idModelo");
        Objects.requireNonNull(versao, "versao");
    }

    /** Valida os dois valores brutos acumulando os erros em {@code validacao}; devolve null se algum for recusado. */
    public static ChaveModelo de(Validacao validacao, String idModelo, Integer versao) {
        IdModelo id = validacao.valor("idModelo", () -> new IdModelo(idModelo));
        Versao numero = validacao.valor("versao", () -> Versao.de(versao));
        return id == null || numero == null ? null : new ChaveModelo(id, numero);
    }

    @Override
    public String toString() {
        return idModelo + " v" + versao.valor();
    }
}

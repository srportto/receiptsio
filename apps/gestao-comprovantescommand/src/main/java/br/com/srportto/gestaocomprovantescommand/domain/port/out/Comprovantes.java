package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.Comprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.NovoComprovante;

/** Gravação de comprovantes emitidos (design D5); o adaptador devolve o que o banco persistiu. */
public interface Comprovantes {

    /** Insere o comprovante e devolve a linha persistida, com o {@code idComprovante} e a {@code dataHoraEmissao} do banco. */
    Comprovante gravar(NovoComprovante novo);
}
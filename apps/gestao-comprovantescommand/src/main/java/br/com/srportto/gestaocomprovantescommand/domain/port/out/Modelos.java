package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import java.util.Optional;

/** Porta de saída dos modelos. */
public interface Modelos {

    boolean existe(ChaveModelo chave);

    Optional<Modelo> buscar(ChaveModelo chave);

    /** Grava em RASCUNHO e devolve o modelo com versão de controle e datas do banco. */
    Modelo criar(NovoModelo novo);

    /** Grava o modelo alterado (lock otimista na versão de controle carregada) e devolve-o com a versão nova. */
    Modelo alterar(Modelo alterado);
}

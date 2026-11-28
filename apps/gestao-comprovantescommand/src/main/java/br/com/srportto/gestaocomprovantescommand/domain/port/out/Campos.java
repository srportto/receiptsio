package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.NovoCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/** Porta de saída dos campos do catálogo. */
public interface Campos {

    /** Grava e devolve o campo com id e datas preenchidos pelo banco. */
    Campo criar(NovoCampo novo);

    Optional<Campo> buscar(IdCampo idCampo);

    /** Os campos existentes entre os pedidos, numa consulta só ({@code WHERE id_campo IN (...)}); ausentes ficam fora. */
    Map<IdCampo, Campo> buscarPorIds(Set<IdCampo> ids);

    /** Nome comparado sem distinguir maiúsculas; a UNIQUE do banco continua sendo a árbitra de corridas. */
    boolean existeComNomeETipo(Nome nomeCampo, TipoDado tipoDado);
}

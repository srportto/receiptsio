package br.com.srportto.gestaocomprovantescommand.domain.port.out;

import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import java.util.Optional;

/** Porta de saída dos modelos. */
public interface Modelos {

    boolean existe(ChaveModelo chave);

    Optional<Modelo> buscar(ChaveModelo chave);

    /**
     * Único caminho de criação de modelo (design D2). Adquire o advisory lock transacional do {@code idModelo} e só
     * então lê {@code max(versao)}: a criação de versões de um mesmo idModelo fica serializada, e quem chega depois
     * enxerga a versão que o anterior acabou de gravar. Devolve vazio se o idModelo ainda não tem nenhuma versão.
     *
     * <p>O lock vale até o fim da <em>transação</em> (não da chamada): quem chama deve estar dentro da mesma
     * transação que vai inserir a versão com {@link #criar(ChaveModelo, NovoModelo)}, e o commit o libera. Espera
     * além do lock_timeout da sessão (2 s) vira 503 pelo tratador central.
     */
    Optional<Versao> travarEObterMaiorVersao(IdModelo idModelo);

    /**
     * Grava em RASCUNHO e devolve o modelo com versão de controle e datas do banco. Só chamar depois de
     * {@link #travarEObterMaiorVersao(IdModelo)} na mesma transação, para que {@code chave} seja a próxima versão.
     */
    Modelo criar(ChaveModelo chave, NovoModelo novo);

    /** Grava o modelo alterado (lock otimista na versão de controle carregada) e devolve-o com a versão nova. */
    Modelo alterar(Modelo alterado);

    /**
     * Carrega o modelo com {@code SELECT ... FOR UPDATE} (publicação, design D3 passo 1): quem chega depois espera o
     * commit de quem o travou, limitado pelo lock_timeout (503). Vazio se não existe.
     */
    Optional<Modelo> travarEBuscar(ChaveModelo chave);

    /**
     * Leva o modelo para ATIVO (publicação): {@code UPDATE} com {@code data_version + 1} condicionado à versão de
     * {@code publicado} (a que foi conferida com o If-Match). O trigger {@code fn_modelo_imutavel} revalida as
     * pré-condições; a rejeição dele sai como 409 pelo tratador central.
     */
    Modelo publicar(Modelo publicado);
}

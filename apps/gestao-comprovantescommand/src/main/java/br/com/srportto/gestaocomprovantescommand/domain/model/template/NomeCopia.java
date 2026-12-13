package br.com.srportto.gestaocomprovantescommand.domain.model.template;

import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;

/**
 * Nome do template copiado no clone (P5, design D4): {@code nomeOrigem + " (cópia vN)"}. Quando o total passa de 100
 * caracteres, a origem é truncada antes do sufixo, sem espaço sobrando no fim. Contagem por code points, como o
 * {@link Nome}.
 */
public final class NomeCopia {

    private NomeCopia() {
    }

    public static Nome de(Nome nomeOrigem, Versao versaoNova) {
        String sufixo = " (cópia v" + versaoNova.valor() + ")";
        int espacoParaOrigem = Nome.MAXIMO_CARACTERES - sufixo.codePointCount(0, sufixo.length());
        String origem = nomeOrigem.valor();
        int tamanhoOrigem = origem.codePointCount(0, origem.length());
        if (tamanhoOrigem > espacoParaOrigem) {
            int fim = origem.offsetByCodePoints(0, espacoParaOrigem);
            origem = origem.substring(0, fim).stripTrailing();
        }
        return new Nome(origem + sufixo);
    }
}

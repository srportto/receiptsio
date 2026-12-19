package br.com.srportto.gestaocomprovantescommand.infrastructure.web;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.Comprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.DetalheTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** Corpos de resposta do contrato (schemas Campo, Modelo, TemplateEstrutural, TemplateVariavel, ComprovanteEmitido), em camelCase. */
final class Representacoes {

    private Representacoes() {
    }

    record CampoJson(long idCampo, String nomeCampo, String tipoDado, String descricaoBase,
            OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao) {

        static CampoJson de(Campo campo) {
            return new CampoJson(campo.idCampo().valor(), campo.nomeCampo().valor(), campo.tipoDado().name(),
                    texto(campo.descricaoBase()), campo.dataHoraCriacao(), campo.dataHoraAtualizacao());
        }
    }

    record ModeloJson(String idModelo, int versao, String descricao, String situacao, String idTemplateEstrutural,
            String idTemplateVariavel, OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao) {

        static ModeloJson de(Modelo modelo) {
            return new ModeloJson(modelo.chave().idModelo().valor(), modelo.chave().versao().valor(),
                    modelo.descricao().valor(), modelo.situacao().name(), id(modelo.idTemplateEstrutural()),
                    id(modelo.idTemplateVariavel()), modelo.dataHoraCriacao(), modelo.dataHoraAtualizacao());
        }
    }

    /** Comprovante emitido: valores na forma de emissão (null preservado) e indexadores com posição como chave. */
    record ComprovanteEmitidoJson(String idComprovante, String idModelo, int versao, Map<String, Object> valores,
            Map<String, String> indexadores, OffsetDateTime dataHoraEmissao) {

        static ComprovanteEmitidoJson de(Comprovante comprovante) {
            return new ComprovanteEmitidoJson(comprovante.idComprovante().toString(),
                    comprovante.chave().idModelo().valor(), comprovante.chave().versao().valor(),
                    comprovante.valores(), comprovante.indexadores(), comprovante.dataHoraEmissao());
        }
    }

    record CampoEstruturalJson(long idCampo, String nomeCampo, String tipoDado, int ordem, boolean aceitaNuloVazio,
            Integer posicaoIndexador, String descricaoCampoTemplate, String descricaoBase, String descricaoEfetiva) {
    }

    record CampoVariavelJson(long idCampo, String nomeCampo, String tipoDado, int ordem, boolean aceitaNuloVazio,
            String descricaoCampoTemplate, String descricaoBase, String descricaoEfetiva) {
    }

    record TemplateEstruturalJson(String idTemplate, String nome, String descricao, String situacao,
            OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao, List<CampoEstruturalJson> campos) {

        static TemplateEstruturalJson de(DetalheTemplate<TemplateEstrutural> detalhe) {
            TemplateEstrutural t = detalhe.template();
            var campos = t.campos().stream().map(a -> estrutural(a, campo(detalhe.campos(), a.idCampo()))).toList();
            return new TemplateEstruturalJson(t.idTemplate().toString(), t.nome().valor(), texto(t.descricao()),
                    t.situacao().name(), t.dataHoraCriacao(), t.dataHoraAtualizacao(), campos);
        }
    }

    record TemplateVariavelJson(String idTemplate, String nome, String descricao, String situacao,
            OffsetDateTime dataHoraCriacao, OffsetDateTime dataHoraAtualizacao, List<CampoVariavelJson> campos) {

        static TemplateVariavelJson de(DetalheTemplate<TemplateVariavel> detalhe) {
            TemplateVariavel t = detalhe.template();
            var campos = t.campos().stream().map(a -> variavel(a, campo(detalhe.campos(), a.idCampo()))).toList();
            return new TemplateVariavelJson(t.idTemplate().toString(), t.nome().valor(), texto(t.descricao()),
                    t.situacao().name(), t.dataHoraCriacao(), t.dataHoraAtualizacao(), campos);
        }
    }

    private static CampoEstruturalJson estrutural(AssociacaoEstrutural a, Campo campo) {
        String propria = texto(a.descricaoCampoTemplate());
        String base = texto(campo.descricaoBase());
        return new CampoEstruturalJson(campo.idCampo().valor(), campo.nomeCampo().valor(), campo.tipoDado().name(),
                a.ordem().valor(), a.aceitaNuloVazio(),
                a.posicaoIndexador() == null ? null : a.posicaoIndexador().valor(), propria, base,
                propria != null ? propria : base);
    }

    private static CampoVariavelJson variavel(AssociacaoVariavel a, Campo campo) {
        String propria = texto(a.descricaoCampoTemplate());
        String base = texto(campo.descricaoBase());
        return new CampoVariavelJson(campo.idCampo().valor(), campo.nomeCampo().valor(), campo.tipoDado().name(),
                a.ordem().valor(), a.aceitaNuloVazio(), propria, base, propria != null ? propria : base);
    }

    private static Campo campo(Map<IdCampo, Campo> campos, IdCampo id) {
        Campo campo = campos.get(id);
        if (campo == null) {
            // a FK garante o campo; faltar aqui é defeito do caso de uso, não do cliente
            throw new IllegalStateException("campo " + id + " da associação não foi carregado");
        }
        return campo;
    }

    private static String texto(Descricao descricao) {
        return descricao == null ? null : descricao.valor();
    }

    private static String id(IdTemplate id) {
        return id == null ? null : id.toString();
    }
}

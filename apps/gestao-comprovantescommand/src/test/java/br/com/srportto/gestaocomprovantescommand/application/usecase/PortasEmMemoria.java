package br.com.srportto.gestaocomprovantescommand.application.usecase;

import br.com.srportto.gestaocomprovantescommand.domain.model.campo.Campo;
import br.com.srportto.gestaocomprovantescommand.domain.model.campo.NovoCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.Comprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.comprovante.NovoComprovante;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ChaveIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.ReservaChave;
import br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia.RespostaCriacao;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.Modelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.modelo.NovoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.Diferenca;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.NovoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.SubstituicaoCampos;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.TemplateVariavel;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.ChaveModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Descricao;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdCampo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.IdTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Nome;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Versao;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Campos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.ChavesIdempotencia;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Comprovantes;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Modelos;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesEstruturais;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.TemplatesVariaveis;
import br.com.srportto.gestaocomprovantescommand.domain.port.out.Transacao;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;
import java.util.stream.Collectors;

/**
 * Portas de saída simuladas em memória, com transação de verdade no sentido que importa aos testes: exceção dentro
 * de {@link Transacao#executar} restaura todas as tabelas (inclusive a das chaves de idempotência), como o rollback.
 * As gravações sobem a versão de controle como o {@code @Version} do JPA e recusam versão carregada desatualizada.
 */
final class PortasEmMemoria {

    static final OffsetDateTime CRIACAO = OffsetDateTime.parse("2026-11-01T10:00:00-03:00");
    static final Clock RELOGIO = Clock.fixed(Instant.parse("2026-11-28T15:00:00Z"), ZoneId.of("America/Sao_Paulo"));
    static final OffsetDateTime AGORA = OffsetDateTime.now(RELOGIO);

    final CamposEmMemoria campos = new CamposEmMemoria();
    final ModelosEmMemoria modelos = new ModelosEmMemoria();
    final EstruturaisEmMemoria estruturais = new EstruturaisEmMemoria();
    final VariaveisEmMemoria variaveis = new VariaveisEmMemoria();
    final ChavesEmMemoria chaves = new ChavesEmMemoria();
    final ComprovantesEmMemoria comprovantes = new ComprovantesEmMemoria();
    final TransacaoEmMemoria transacao =
            new TransacaoEmMemoria(List.of(campos, modelos, estruturais, variaveis, chaves, comprovantes));

    // ------------------------------------------------------------ representações (simulam a borda web)

    static RespostaCriacao representar(Campo campo) {
        return new RespostaCriacao(201, "/campos/" + campo.idCampo(), null, "{\"idCampo\":" + campo.idCampo() + "}");
    }

    static RespostaCriacao representar(Modelo modelo) {
        var chave = modelo.chave();
        return new RespostaCriacao(201, "/modelos/" + chave.idModelo() + "/versoes/" + chave.versao().valor(),
                "\"" + modelo.versaoControle() + "\"", "{\"idModelo\":\"" + chave.idModelo() + "\"}");
    }

    static RespostaCriacao representar(TemplateEstrutural template) {
        return new RespostaCriacao(201, "/templates-estruturais/" + template.idTemplate(),
                "\"" + template.versaoControle() + "\"", "{\"idTemplate\":\"" + template.idTemplate() + "\"}");
    }

    static RespostaCriacao representar(TemplateVariavel template) {
        return new RespostaCriacao(201, "/templates-variaveis/" + template.idTemplate(),
                "\"" + template.versaoControle() + "\"", "{\"idTemplate\":\"" + template.idTemplate() + "\"}");
    }

    static RespostaCriacao representar(Comprovante comprovante) {
        var chave = comprovante.chave();
        return new RespostaCriacao(201, "/comprovantes/" + comprovante.idComprovante(), null,
                "{\"idComprovante\":\"" + comprovante.idComprovante() + "\",\"idModelo\":\""
                        + chave.idModelo().valor() + "\",\"versao\":" + chave.versao().valor() + "}");
    }

    // ------------------------------------------------------------ infraestrutura das tabelas

    /** Tabela em memória que sabe tirar foto de si mesma para o rollback. */
    abstract static class Tabela<K, V> {
        final Map<K, V> linhas = new LinkedHashMap<>();

        Runnable fotografar() {
            var copia = new LinkedHashMap<>(linhas);
            return () -> {
                linhas.clear();
                linhas.putAll(copia);
            };
        }
    }

    static final class TransacaoEmMemoria implements Transacao {
        private final List<Tabela<?, ?>> tabelas;
        int iniciadas;
        int desfeitas;
        int leituras;

        TransacaoEmMemoria(List<Tabela<?, ?>> tabelas) {
            this.tabelas = tabelas;
        }

        @Override
        public <T> T executar(Supplier<T> trabalho) {
            iniciadas++;
            List<Runnable> restauracoes = tabelas.stream().map(Tabela::fotografar).toList();
            try {
                return trabalho.get();
            } catch (RuntimeException erro) {
                desfeitas++;
                restauracoes.forEach(Runnable::run);
                throw erro;
            }
        }

        @Override
        public <T> T consultar(Supplier<T> leitura) {
            leituras++;
            return leitura.get();
        }
    }

    // ------------------------------------------------------------ campos

    static final class CamposEmMemoria extends Tabela<IdCampo, Campo> implements Campos {
        private long sequencia = 100;

        Campo semear(String nome, TipoDado tipo) {
            return criar(new NovoCampo(new Nome(nome), tipo, new Descricao("base de " + nome)));
        }

        @Override
        public Campo criar(NovoCampo novo) {
            var campo = new Campo(new IdCampo(++sequencia), novo.nomeCampo(), novo.tipoDado(), novo.descricaoBase(),
                    CRIACAO, CRIACAO);
            linhas.put(campo.idCampo(), campo);
            return campo;
        }

        @Override
        public Optional<Campo> buscar(IdCampo idCampo) {
            return Optional.ofNullable(linhas.get(idCampo));
        }

        @Override
        public Map<IdCampo, Campo> buscarPorIds(Set<IdCampo> ids) {
            return linhas.entrySet().stream().filter(linha -> ids.contains(linha.getKey()))
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        }

        @Override
        public boolean existeComNomeETipo(Nome nomeCampo, TipoDado tipoDado) {
            return linhas.values().stream().anyMatch(campo -> campo.tipoDado() == tipoDado
                    && campo.nomeCampo().valor().equalsIgnoreCase(nomeCampo.valor()));
        }
    }

    // ------------------------------------------------------------ modelos

    static final class ModelosEmMemoria extends Tabela<ChaveModelo, Modelo> implements Modelos {

        Modelo semear(String idModelo, int versao, SituacaoModelo situacao, IdTemplate estrutural,
                IdTemplate variavel, long versaoControle) {
            var modelo = new Modelo(new ChaveModelo(new IdModelo(idModelo), new Versao(versao)),
                    new Descricao(idModelo + " v" + versao), situacao, estrutural, variavel, versaoControle,
                    CRIACAO, CRIACAO);
            linhas.put(modelo.chave(), modelo);
            return modelo;
        }

        @Override
        public boolean existe(ChaveModelo chave) {
            return linhas.containsKey(chave);
        }

        @Override
        public Optional<Modelo> buscar(ChaveModelo chave) {
            return Optional.ofNullable(linhas.get(chave));
        }

        @Override
        public Optional<Versao> travarEObterMaiorVersao(IdModelo idModelo) {
            return linhas.keySet().stream().filter(chave -> chave.idModelo().equals(idModelo))
                    .map(ChaveModelo::versao).max(Comparator.comparingInt(Versao::valor));
        }

        @Override
        public Modelo criar(ChaveModelo chave, NovoModelo novo) {
            var modelo = new Modelo(chave, novo.descricao(), novo.situacao(), novo.idTemplateEstrutural(),
                    novo.idTemplateVariavel(), 0, CRIACAO, CRIACAO);
            linhas.put(modelo.chave(), modelo);
            return modelo;
        }

        @Override
        public Modelo alterar(Modelo alterado) {
            exigirMesmaVersao(linhas.get(alterado.chave()).versaoControle(), alterado.versaoControle());
            var salvo = new Modelo(alterado.chave(), alterado.descricao(), alterado.situacao(),
                    alterado.idTemplateEstrutural(), alterado.idTemplateVariavel(), alterado.versaoControle() + 1,
                    alterado.dataHoraCriacao(), alterado.dataHoraAtualizacao());
            linhas.put(salvo.chave(), salvo);
            return salvo;
        }

        @Override
        public Optional<Modelo> travarEBuscar(ChaveModelo chave) {
            return buscar(chave);
        }

        @Override
        public Modelo publicar(Modelo publicado) {
            return alterar(publicado);
        }
    }

    // ------------------------------------------------------------ templates

    static final class EstruturaisEmMemoria extends Tabela<IdTemplate, TemplateEstrutural>
            implements TemplatesEstruturais {
        Diferenca<AssociacaoEstrutural> ultimaDiferenca;

        TemplateEstrutural semear(SituacaoTemplate situacao, List<AssociacaoEstrutural> campos) {
            var template = new TemplateEstrutural(new IdTemplate(UUID.randomUUID()), new Nome("Estrutura"), null,
                    situacao, 3, CRIACAO, CRIACAO, campos);
            linhas.put(template.idTemplate(), template);
            return template;
        }

        @Override
        public boolean existe(IdTemplate idTemplate) {
            return linhas.containsKey(idTemplate);
        }

        @Override
        public Optional<TemplateEstrutural> buscar(IdTemplate idTemplate) {
            return Optional.ofNullable(linhas.get(idTemplate));
        }

        @Override
        public TemplateEstrutural criar(NovoTemplate novo) {
            var template = new TemplateEstrutural(new IdTemplate(UUID.randomUUID()), novo.nome(), novo.descricao(),
                    SituacaoTemplate.RASCUNHO, 0, CRIACAO, CRIACAO, List.of());
            linhas.put(template.idTemplate(), template);
            return template;
        }

        @Override
        public TemplateEstrutural alterar(TemplateEstrutural alterado) {
            return gravarComNovaVersao(alterado);
        }

        @Override
        public Optional<TemplateEstrutural> travarEBuscar(IdTemplate idTemplate) {
            return buscar(idTemplate);
        }

        @Override
        public void marcarPublicado(IdTemplate idTemplate, OffsetDateTime agora) {
            TemplateEstrutural atual = linhas.get(idTemplate);
            gravarComNovaVersao(new TemplateEstrutural(idTemplate, atual.nome(), atual.descricao(),
                    SituacaoTemplate.PUBLICADO, atual.versaoControle(), atual.dataHoraCriacao(), agora,
                    atual.campos()));
        }

        @Override
        public void copiarAssociacoes(IdTemplate origem, IdTemplate destino) {
            throw new UnsupportedOperationException("cópia de associações não coberta pelos testes de aplicação");
        }

        @Override
        public TemplateEstrutural substituirCampos(
                SubstituicaoCampos<TemplateEstrutural, AssociacaoEstrutural> substituicao) {
            ultimaDiferenca = substituicao.diferenca();
            return gravarComNovaVersao(substituicao.template());
        }

        private TemplateEstrutural gravarComNovaVersao(TemplateEstrutural t) {
            exigirMesmaVersao(linhas.get(t.idTemplate()).versaoControle(), t.versaoControle());
            var salvo = new TemplateEstrutural(t.idTemplate(), t.nome(), t.descricao(), t.situacao(),
                    t.versaoControle() + 1, t.dataHoraCriacao(), t.dataHoraAtualizacao(), t.campos());
            linhas.put(salvo.idTemplate(), salvo);
            return salvo;
        }
    }

    static final class VariaveisEmMemoria extends Tabela<IdTemplate, TemplateVariavel>
            implements TemplatesVariaveis {
        Diferenca<AssociacaoVariavel> ultimaDiferenca;

        TemplateVariavel semear(SituacaoTemplate situacao, List<AssociacaoVariavel> campos) {
            var template = new TemplateVariavel(new IdTemplate(UUID.randomUUID()), new Nome("Variáveis"), null,
                    situacao, 1, CRIACAO, CRIACAO, campos);
            linhas.put(template.idTemplate(), template);
            return template;
        }

        @Override
        public boolean existe(IdTemplate idTemplate) {
            return linhas.containsKey(idTemplate);
        }

        @Override
        public Optional<TemplateVariavel> buscar(IdTemplate idTemplate) {
            return Optional.ofNullable(linhas.get(idTemplate));
        }

        @Override
        public TemplateVariavel criar(NovoTemplate novo) {
            var template = new TemplateVariavel(new IdTemplate(UUID.randomUUID()), novo.nome(), novo.descricao(),
                    SituacaoTemplate.RASCUNHO, 0, CRIACAO, CRIACAO, List.of());
            linhas.put(template.idTemplate(), template);
            return template;
        }

        @Override
        public TemplateVariavel alterar(TemplateVariavel alterado) {
            exigirMesmaVersao(linhas.get(alterado.idTemplate()).versaoControle(), alterado.versaoControle());
            var salvo = new TemplateVariavel(alterado.idTemplate(), alterado.nome(), alterado.descricao(),
                    alterado.situacao(), alterado.versaoControle() + 1, alterado.dataHoraCriacao(),
                    alterado.dataHoraAtualizacao(), alterado.campos());
            linhas.put(salvo.idTemplate(), salvo);
            return salvo;
        }

        @Override
        public Optional<TemplateVariavel> travarEBuscar(IdTemplate idTemplate) {
            return buscar(idTemplate);
        }

        @Override
        public void marcarPublicado(IdTemplate idTemplate, OffsetDateTime agora) {
            TemplateVariavel atual = linhas.get(idTemplate);
            linhas.put(idTemplate, new TemplateVariavel(idTemplate, atual.nome(), atual.descricao(),
                    SituacaoTemplate.PUBLICADO, atual.versaoControle() + 1, atual.dataHoraCriacao(), agora,
                    atual.campos()));
        }

        @Override
        public void copiarAssociacoes(IdTemplate origem, IdTemplate destino) {
            throw new UnsupportedOperationException("cópia de associações não coberta pelos testes de aplicação");
        }

        @Override
        public TemplateVariavel substituirCampos(
                SubstituicaoCampos<TemplateVariavel, AssociacaoVariavel> substituicao) {
            ultimaDiferenca = substituicao.diferenca();
            TemplateVariavel t = substituicao.template();
            exigirMesmaVersao(linhas.get(t.idTemplate()).versaoControle(), t.versaoControle());
            var salvo = new TemplateVariavel(t.idTemplate(), t.nome(), t.descricao(), t.situacao(),
                    t.versaoControle() + 1, t.dataHoraCriacao(), t.dataHoraAtualizacao(), t.campos());
            linhas.put(salvo.idTemplate(), salvo);
            return salvo;
        }
    }

    // ------------------------------------------------------------ chaves de idempotência

    record Linha(String hashCorpo, RespostaCriacao resposta) {
    }

    /** Simula o INSERT ... ON CONFLICT DO NOTHING + SELECT da linha existente. */
    static final class ChavesEmMemoria extends Tabela<ChaveIdempotencia, Linha> implements ChavesIdempotencia {

        @Override
        public ReservaChave reservar(ChaveIdempotencia chave, String hashCorpo) {
            Linha existente = linhas.putIfAbsent(chave, new Linha(hashCorpo, null));
            return existente == null
                    ? new ReservaChave.Nova()
                    : new ReservaChave.Existente(existente.hashCorpo(), existente.resposta());
        }

        @Override
        public void gravarResposta(ChaveIdempotencia chave, RespostaCriacao resposta) {
            linhas.put(chave, new Linha(linhas.get(chave).hashCorpo(), resposta));
        }
    }

    // ------------------------------------------------------------ comprovantes

    /** Tabela de comprovantes gravados: o id e o instante são gerados aqui como o banco gera (uuidv7() e now()). */
    static final class ComprovantesEmMemoria extends Tabela<UUID, Comprovante> implements Comprovantes {

        @Override
        public Comprovante gravar(NovoComprovante novo) {
            var comprovante = new Comprovante(UUID.randomUUID(), novo.chave(), novo.valores(), novo.indexadores(),
                    AGORA);
            linhas.put(comprovante.idComprovante(), comprovante);
            return comprovante;
        }
    }

    /** O lock otimista do JPA: gravar a partir de versão desatualizada falha. */
    private static void exigirMesmaVersao(long gravada, long carregada) {
        if (gravada != carregada) {
            throw new IllegalStateException("lock otimista: versão " + carregada + " desatualizada (" + gravada + ")");
        }
    }
}

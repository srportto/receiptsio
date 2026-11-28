package br.com.srportto.gestaocomprovantescommand.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import br.com.srportto.gestaocomprovantescommand.domain.exception.RecursoNaoEncontradoException;
import br.com.srportto.gestaocomprovantescommand.domain.model.template.AssociacaoEstrutural;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.Ordem;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoModelo;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.SituacaoTemplate;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.ConsultarRecursoEditavelUseCase;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** GETs editáveis: encontrado (com versão de controle), 404 para ausente, 400 para path malformado. */
class ConsultarRecursoEditavelServiceTest {

    PortasEmMemoria portas;
    ConsultarRecursoEditavelUseCase consultar;

    @BeforeEach
    void iniciar() {
        portas = new PortasEmMemoria();
        consultar = new ConsultarRecursoEditavelService(portas.transacao, portas.campos, portas.modelos,
                portas.estruturais, portas.variaveis);
    }

    @Test
    @DisplayName("Campo: encontrado, ausente (404) e id 0 (400)")
    void campo() {
        var valor = portas.campos.semear("valor", TipoDado.DECIMAL);
        assertEquals(valor, consultar.campo(valor.idCampo().valor()));
        assertThrows(RecursoNaoEncontradoException.class, () -> consultar.campo(9999L));
        assertEquals(List.of("idCampo"), Erros.de400(() -> consultar.campo(0L)));
    }

    @Test
    @DisplayName("Modelo: encontrado com a versão de controle; versão inexistente é 404")
    void modelo() {
        portas.modelos.semear("COMPPIX", 3, SituacaoModelo.RASCUNHO, null, null, 7);
        assertEquals(7, consultar.modelo("COMPPIX", 3).versaoControle());
        assertThrows(RecursoNaoEncontradoException.class, () -> consultar.modelo("COMPPIX", 999));
    }

    @Test
    @DisplayName("Template estrutural: campos em ordem e dados dos campos; UUID inexistente 404; malformado 400")
    void templateEstrutural() {
        var valor = portas.campos.semear("valor", TipoDado.DECIMAL);
        var data = portas.campos.semear("data", TipoDado.DATA);
        var template = portas.estruturais.semear(SituacaoTemplate.RASCUNHO, List.of(
                new AssociacaoEstrutural(valor.idCampo(), new Ordem(2), true, null, null),
                new AssociacaoEstrutural(data.idCampo(), new Ordem(1), true, null, null)));
        var detalhe = consultar.templateEstrutural(template.idTemplate().toString());
        assertEquals(List.of(data.idCampo(), valor.idCampo()),
                detalhe.template().campos().stream().map(AssociacaoEstrutural::idCampo).toList());
        assertEquals(valor, detalhe.campos().get(valor.idCampo()));
        assertEquals(1, portas.transacao.leituras);
        assertThrows(RecursoNaoEncontradoException.class,
                () -> consultar.templateEstrutural(UUID.randomUUID().toString()));
        assertEquals(List.of("idTemplate"), Erros.de400(() -> consultar.templateEstrutural("x")));
    }

    @Test
    @DisplayName("Template variável: encontrado com a situação")
    void templateVariavel() {
        var template = portas.variaveis.semear(SituacaoTemplate.PUBLICADO, List.of());
        assertEquals(SituacaoTemplate.PUBLICADO,
                consultar.templateVariavel(template.idTemplate().toString()).template().situacao());
    }
}

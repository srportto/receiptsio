package br.com.srportto.gestaocomprovantescommand.application.usecase;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import br.com.srportto.gestaocomprovantescommand.domain.exception.CampoJaExisteException;
import br.com.srportto.gestaocomprovantescommand.domain.model.valor.TipoDado;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarCampoUseCase;
import br.com.srportto.gestaocomprovantescommand.domain.port.in.CriarCampoUseCase.Comando;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** POST /campos: criação, unicidade nome+tipo e validação antes do banco. */
class CriarCampoServiceTest {

    PortasEmMemoria portas;
    CriarCampoUseCase servico;

    @BeforeEach
    void iniciar() {
        portas = new PortasEmMemoria();
        portas.campos.semear("valor", TipoDado.DECIMAL);
        servico = new CriarCampoService(portas.transacao, portas.chaves, portas.campos, PortasEmMemoria::representar);
    }

    @Test
    @DisplayName("Campo novo: 201 com Location do id gerado")
    void campoNovo() {
        var resposta = servico.criar(new Comando("k1", "codigo_autenticacao", "TEXTO", null));
        assertEquals(201, resposta.status());
        assertEquals("/campos/102", resposta.location());
        assertEquals(2, portas.campos.linhas.size());
    }

    @Test
    @DisplayName("Nome (sem distinguir maiúsculas) e tipo repetidos: 409, nada criado, chave não gravada")
    void nomeETipoRepetidos() {
        assertThrows(CampoJaExisteException.class, () -> servico.criar(new Comando("k1", "VALOR", "DECIMAL", null)));
        assertEquals(1, portas.campos.linhas.size());
        assertTrue(portas.chaves.linhas.isEmpty());
    }

    @Test
    @DisplayName("Mesmo nome com outro tipo é aceito")
    void mesmoNomeOutroTipo() {
        assertEquals(201, servico.criar(new Comando("k1", "valor", "TEXTO", null)).status());
    }

    @Test
    @DisplayName("Tipo fora do domínio: 400 em tipoDado, sem abrir transação")
    void tipoForaDoDominio() {
        assertEquals(List.of("tipoDado"), Erros.de400(() -> servico.criar(new Comando("k1", "x", "MOEDA", null))));
        assertEquals(0, portas.transacao.iniciadas);
    }

    @Test
    @DisplayName("Sem Idempotency-Key e com corpo inválido: todos os erros juntos")
    void variosErros() {
        assertEquals(List.of("Idempotency-Key", "nomeCampo", "tipoDado"),
                Erros.de400(() -> servico.criar(new Comando(null, "  ", "MOEDA", null))));
    }
}

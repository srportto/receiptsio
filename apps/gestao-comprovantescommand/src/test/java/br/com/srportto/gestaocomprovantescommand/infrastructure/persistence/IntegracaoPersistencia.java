package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import java.time.OffsetDateTime;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * Base dos testes de persistência: o mesmo contexto dos testes de API (servidor real, banco real, role
 * {@code catalogo_escrita}), reaproveitado pelo cache de contexto do Spring.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
abstract class IntegracaoPersistencia {

    /** Instante fixo, sem frações abaixo de microssegundo (precisão do TIMESTAMPTZ). */
    static final OffsetDateTime AGORA = OffsetDateTime.parse("2026-11-28T12:34:56.123456-03:00");

    @DynamicPropertySource
    static void banco(DynamicPropertyRegistry registro) {
        BancoDeTeste.registrar(registro);
    }
}

package br.com.srportto.gestaocomprovantescommand.domain.model.validacao;

import br.com.srportto.gestaocomprovantescommand.domain.exception.EntradaInvalidaException;
import br.com.srportto.gestaocomprovantescommand.domain.exception.ValorInvalidoException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Acumulador de erros de entrada: cada tipo de valor recusa o próprio valor com {@link ValorInvalidoException}, e
 * aqui o erro ganha o nome do parâmetro (header, path ou caminho no corpo, como {@code campos[2].ordem}). No fim,
 * {@link #confirmar()} lança uma única {@link EntradaInvalidaException} com todos os erros juntos (400).
 */
public final class Validacao {

    private final List<ErroValidacao> erros = new ArrayList<>();

    /** Recusa a ausência do valor; usado dentro das fábricas dos tipos de valor. */
    public static <T> T obrigatorio(T valor) {
        if (valor == null) {
            throw new ValorInvalidoException("é obrigatório");
        }
        return valor;
    }

    /** Cria o valor; se ele for recusado, registra o erro no parâmetro e devolve {@code null}. */
    public <T> T valor(String parametro, Supplier<T> criacao) {
        try {
            return criacao.get();
        } catch (ValorInvalidoException recusa) {
            erros.add(new ErroValidacao(parametro, recusa.getMessage()));
            return null;
        }
    }

    /** Como {@link #valor}, mas valor bruto ausente é aceito e vira {@code null}. */
    public <T> T opcional(String parametro, Object bruto, Supplier<T> criacao) {
        return bruto == null ? null : valor(parametro, criacao);
    }

    public void erro(String parametro, String mensagem) {
        erros.add(new ErroValidacao(parametro, mensagem));
    }

    /** Marca para {@link #semErrosDesde}: permite saber se um trecho da validação produziu erro. */
    public int marca() {
        return erros.size();
    }

    public boolean semErrosDesde(int marca) {
        return erros.size() == marca;
    }

    public List<ErroValidacao> erros() {
        return List.copyOf(erros);
    }

    /** Lança todos os erros acumulados de uma vez; sem erros, não faz nada. */
    public void confirmar() {
        if (!erros.isEmpty()) {
            throw new EntradaInvalidaException(erros());
        }
    }
}

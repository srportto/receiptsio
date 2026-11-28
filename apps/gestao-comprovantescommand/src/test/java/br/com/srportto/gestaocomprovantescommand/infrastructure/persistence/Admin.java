package br.com.srportto.gestaocomprovantescommand.infrastructure.persistence;

import br.com.srportto.gestaocomprovantescommand.BancoDeTeste;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;

/** Consultas e ajustes como superusuário, fora da aplicação: conferir o que de fato ficou gravado no banco. */
public final class Admin {

    private Admin() {
    }

    /** Primeira coluna da primeira linha (ou null). */
    public static Object valor(String sql, Object... parametros) {
        List<Object> linhas = coluna(sql, parametros);
        return linhas.isEmpty() ? null : linhas.getFirst();
    }

    public static long numero(String sql, Object... parametros) {
        return ((Number) valor(sql, parametros)).longValue();
    }

    /** Primeira coluna de todas as linhas. */
    public static List<Object> coluna(String sql, Object... parametros) {
        try (var conexao = BancoDeTeste.conexaoAdmin(); var comando = conexao.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                comando.setObject(i + 1, parametros[i]);
            }
            try (var resultado = comando.executeQuery()) {
                var valores = new ArrayList<>();
                while (resultado.next()) {
                    valores.add(resultado.getObject(1));
                }
                return valores;
            }
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }

    public static int executar(String sql, Object... parametros) {
        try (var conexao = BancoDeTeste.conexaoAdmin(); var comando = conexao.prepareStatement(sql)) {
            for (int i = 0; i < parametros.length; i++) {
                comando.setObject(i + 1, parametros[i]);
            }
            return comando.executeUpdate();
        } catch (SQLException e) {
            throw new IllegalStateException(sql, e);
        }
    }
}

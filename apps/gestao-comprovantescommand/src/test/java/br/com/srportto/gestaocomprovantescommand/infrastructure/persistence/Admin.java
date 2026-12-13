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

    /**
     * Limpeza de teste de modelo PUBLICADO: os triggers de imutabilidade (que impedem DELETE de ATIVO e de template
     * referenciado) só são desligados nesta conexão, com {@code session_replication_role = replica}, que o superusuário
     * do contêiner de teste pode fixar. A conexão fecha no fim e a configuração some com ela; o resto da suíte não muda.
     */
    public static void apagarIgnorandoTriggers(String... sqls) {
        try (var conexao = BancoDeTeste.conexaoAdmin(); var comando = conexao.createStatement()) {
            comando.execute("SET session_replication_role = replica");
            for (String sql : sqls) {
                comando.execute(sql);
            }
        } catch (SQLException e) {
            throw new IllegalStateException("limpeza de teste falhou", e);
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

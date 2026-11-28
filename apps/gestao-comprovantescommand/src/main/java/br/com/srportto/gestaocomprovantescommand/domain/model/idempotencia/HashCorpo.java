package br.com.srportto.gestaocomprovantescommand.domain.model.idempotencia;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/** SHA-256 (hexadecimal, 64 caracteres) da forma canônica do corpo, gravado junto da chave de idempotência. */
public final class HashCorpo {

    private HashCorpo() {
    }

    public static String de(CorpoCanonico corpo) {
        try {
            byte[] resumo = MessageDigest.getInstance("SHA-256")
                    .digest(corpo.canonico().getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(resumo);
        } catch (NoSuchAlgorithmException e) {
            // SHA-256 é obrigatório em toda JVM (javadoc de MessageDigest): só cai aqui com JVM defeituosa
            throw new IllegalStateException("SHA-256 indisponível", e);
        }
    }
}

package dev.ingressos.pagamentos;

import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

/**
 * Confere o cabeçalho {@code CredPay-Assinatura: t=<epoch>,v1=<hex>}, que é o HMAC-SHA256 de "t.corpo".
 * Comparação em tempo constante e janela de tempo contra reenvio (replay).
 */
public final class AssinaturaWebhook {

    private final byte[] segredo;
    private final Duration tolerancia;

    public AssinaturaWebhook(String segredo, Duration tolerancia) {
        this.segredo = segredo.getBytes(StandardCharsets.UTF_8);
        this.tolerancia = tolerancia;
    }

    public boolean valida(String cabecalho, String corpo, Instant agora) {
        if (cabecalho == null || corpo == null) {
            return false;
        }
        Long instante = null;
        String recebida = null;
        for (String parte : cabecalho.split(",")) {
            String[] kv = parte.trim().split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            if (kv[0].equals("t")) {
                try {
                    instante = Long.parseLong(kv[1]);
                } catch (NumberFormatException e) {
                    return false;
                }
            } else if (kv[0].equals("v1")) {
                recebida = kv[1];
            }
        }
        if (instante == null || recebida == null) {
            return false;
        }
        long diferenca = Math.abs(agora.getEpochSecond() - instante);
        if (diferenca > tolerancia.toSeconds()) {
            return false;
        }
        byte[] esperada = HexFormat.of().formatHex(hmac(instante + "." + corpo)).getBytes(StandardCharsets.US_ASCII);
        return MessageDigest.isEqual(esperada, recebida.getBytes(StandardCharsets.US_ASCII));
    }

    /** Usado nos testes para simular o CredPay. */
    public String assinar(long instante, String corpo) {
        return "t=" + instante + ",v1=" + HexFormat.of().formatHex(hmac(instante + "." + corpo));
    }

    private byte[] hmac(String texto) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(segredo, "HmacSHA256"));
            return mac.doFinal(texto.getBytes(StandardCharsets.UTF_8));
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }
}

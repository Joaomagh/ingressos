package dev.ingressos.comum;

import java.security.SecureRandom;
import java.util.Base64;

/** Geração de códigos aleatórios. Alfabeto sem caracteres ambíguos (0/O, 1/I/L) para leitura humana. */
public final class Codigos {

    private static final SecureRandom ALEATORIO = new SecureRandom();
    private static final char[] LEGIVEL = "23456789ABCDEFGHJKMNPQRSTUVWXYZ".toCharArray();

    private Codigos() {
    }

    /** Ex.: K7Q2-M9XA. Para o comprador falar ao telefone ou digitar. */
    public static String codigoPedido() {
        return legivel(4) + "-" + legivel(4);
    }

    /** Vai no QR code. 20 caracteres do alfabeto legível ≈ 99 bits: impossível de adivinhar. */
    public static String codigoIngresso() {
        return "ING-" + legivel(20);
    }

    /** Token de acesso ao pedido (vai no link do comprador). */
    public static String token() {
        byte[] bytes = new byte[32];
        ALEATORIO.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    private static String legivel(int tamanho) {
        StringBuilder sb = new StringBuilder(tamanho);
        for (int i = 0; i < tamanho; i++) {
            sb.append(LEGIVEL[ALEATORIO.nextInt(LEGIVEL.length)]);
        }
        return sb.toString();
    }
}

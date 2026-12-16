package dev.ingressos.catalogo;

import java.time.Instant;

/** Cartão do evento na vitrine. */
public record EventoResumo(
        String slug,
        String titulo,
        String resumo,
        String categoria,
        Formato formato,
        String cidade,
        String uf,
        Instant inicio,
        Instant fim,
        String produtor,
        Integer precoAPartirDeCentavos,
        boolean gratuito,
        boolean esgotado) {
}

package dev.ingressos.pedidos;

import java.time.Instant;
import java.util.UUID;

public record Pedido(
        UUID id,
        String codigo,
        String tokenAcesso,
        long eventoId,
        long loteId,
        int quantidade,
        int valorCentavos,
        String compradorNome,
        String compradorEmail,
        SituacaoPedido situacao,
        Instant expiraEm,
        String pagamentoId,
        String motivo,
        Instant criadoEm) {

    public boolean gratuito() {
        return valorCentavos == 0;
    }
}

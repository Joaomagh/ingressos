package dev.ingressos.pedidos;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import dev.ingressos.ingressos.IngressoServico;

/** O que o comprador vê na tela de acompanhamento. */
public record PedidoVisao(
        UUID id,
        String codigo,
        SituacaoPedido situacao,
        String motivo,
        Instant expiraEm,
        Instant agora,
        int quantidade,
        int valorCentavos,
        String compradorNome,
        String compradorEmail,
        String tipoIngresso,
        String lote,
        Evento evento,
        List<IngressoServico.Ingresso> ingressos) {

    public record Evento(String slug, String titulo, Instant inicio, String formato, String localNome,
                         String cidade, String uf, boolean cancelado, String motivoCancelamento) {
    }
}

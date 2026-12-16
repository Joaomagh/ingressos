package dev.ingressos.pedidos;

public enum SituacaoPedido {
    AGUARDANDO_PAGAMENTO,
    CONFIRMADO,
    RECUSADO,
    EXPIRADO,
    ESTORNO_PENDENTE,
    ESTORNADO,
    /** Evento cancelado: pedido gratuito ou reserva que ainda não tinha sido paga. */
    CANCELADO;

    /** Situações em que a vaga continua ocupada no lote. */
    public boolean ocupaVaga() {
        return this == AGUARDANDO_PAGAMENTO || this == CONFIRMADO;
    }
}

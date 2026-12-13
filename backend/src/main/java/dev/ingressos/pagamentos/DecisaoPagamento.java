package dev.ingressos.pagamentos;

/** Decisão do gateway, venha de webhook, reconciliação ou do gateway simulado. */
public record DecisaoPagamento(String pagamentoId, SituacaoPagamento situacao) {
}

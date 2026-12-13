package dev.ingressos.pagamentos;

/**
 * Porta do gateway de pagamento. O domínio só conhece esta interface:
 * o CredPay é um adaptador; Mercado Pago ou Stripe seriam outros.
 */
public interface GatewayPagamento {

    /** Cria o pagamento. Repetir com a mesma chave devolve o mesmo pagamento (idempotente). */
    Pagamento criar(String chaveIdempotencia, int valorCentavos, String referenciaExterna);

    Pagamento consultar(String pagamentoId);

    /** Estorno total. Repetir devolve o mesmo resultado. */
    Pagamento estornar(String pagamentoId);

    record Pagamento(String id, SituacaoPagamento situacao) {
    }
}

package dev.ingressos.pagamentos;

public enum SituacaoPagamento {
    PENDENTE, APROVADO, RECUSADO, ESTORNADO;

    static SituacaoPagamento de(String valor) {
        return SituacaoPagamento.valueOf(valor.trim().toUpperCase());
    }
}

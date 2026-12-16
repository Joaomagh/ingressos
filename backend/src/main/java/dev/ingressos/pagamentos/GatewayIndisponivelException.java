package dev.ingressos.pagamentos;

/** Falha de rede ou 5xx do gateway: a operação pode ser repetida com a mesma chave de idempotência. */
public class GatewayIndisponivelException extends RuntimeException {

    public GatewayIndisponivelException(String mensagem, Throwable causa) {
        super(mensagem, causa);
    }
}

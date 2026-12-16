package dev.ingressos.pagamentos;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Gateway controlado pelo teste: registra chamadas e pode simular indisponibilidade. */
public class GatewayFalso implements GatewayPagamento {

    final Map<String, Pagamento> porChave = new ConcurrentHashMap<>();
    final Map<String, Pagamento> porId = new ConcurrentHashMap<>();
    final List<String> estornos = new CopyOnWriteArrayList<>();
    volatile boolean foraDoAr;

    @Override
    public Pagamento criar(String chave, int valorCentavos, String referenciaExterna) {
        if (foraDoAr) {
            throw new GatewayIndisponivelException("fora do ar", null);
        }
        return porChave.computeIfAbsent(chave, c -> {
            var p = new Pagamento("pg_" + UUID.randomUUID(), SituacaoPagamento.PENDENTE);
            porId.put(p.id(), p);
            return p;
        });
    }

    @Override
    public Pagamento consultar(String pagamentoId) {
        return porId.get(pagamentoId);
    }

    @Override
    public Pagamento estornar(String pagamentoId) {
        // Como o CredPay: o estorno é síncrono e devolve o pagamento já ESTORNADO.
        estornos.add(pagamentoId);
        porId.computeIfPresent(pagamentoId, (id, p) -> new Pagamento(id, SituacaoPagamento.ESTORNADO));
        return porId.get(pagamentoId);
    }

    void decidir(String pagamentoId, SituacaoPagamento situacao) {
        porId.put(pagamentoId, new Pagamento(pagamentoId, situacao));
    }

    @TestConfiguration(proxyBeanMethods = false)
    public static class Config {
        @Bean
        @Primary
        GatewayFalso gatewayFalso() {
            return new GatewayFalso();
        }
    }
}

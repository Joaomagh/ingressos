package dev.ingressos.pedidos;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Atualização ao vivo do pedido: o navegador recebe a nova situação assim que ela é gravada. */
@Component
class PedidoSse {

    private static final long TEMPO_LIMITE = Duration.ofMinutes(15).toMillis();

    private final Map<UUID, List<SseEmitter>> assinantes = new ConcurrentHashMap<>();
    private final PedidoConsulta consulta;

    PedidoSse(PedidoConsulta consulta) {
        this.consulta = consulta;
    }

    SseEmitter assinar(UUID pedidoId, PedidoVisao estadoAtual) {
        SseEmitter emissor = new SseEmitter(TEMPO_LIMITE);
        List<SseEmitter> lista = assinantes.computeIfAbsent(pedidoId, id -> new CopyOnWriteArrayList<>());
        lista.add(emissor);
        Runnable remover = () -> lista.remove(emissor);
        emissor.onCompletion(remover);
        emissor.onTimeout(remover);
        emissor.onError(e -> remover.run());
        enviar(emissor, estadoAtual);
        return emissor;
    }

    @TransactionalEventListener(fallbackExecution = true)
    void aoAtualizar(PedidoAtualizado evento) {
        List<SseEmitter> lista = assinantes.get(evento.pedidoId());
        if (lista == null || lista.isEmpty()) {
            return;
        }
        consulta.visao(evento.pedidoId()).ifPresent(visao -> lista.forEach(e -> enviar(e, visao)));
    }

    private void enviar(SseEmitter emissor, PedidoVisao visao) {
        try {
            emissor.send(SseEmitter.event().name("pedido").data(visao));
        } catch (IOException | IllegalStateException e) {
            emissor.completeWithError(e);
        }
    }
}

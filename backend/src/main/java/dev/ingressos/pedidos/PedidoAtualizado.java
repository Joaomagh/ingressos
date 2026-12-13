package dev.ingressos.pedidos;

import java.util.UUID;

/** Publicado a cada mudança de situação; o SSE avisa o navegador depois do commit. */
public record PedidoAtualizado(UUID pedidoId) {
}

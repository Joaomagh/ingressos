package dev.ingressos.pedidos;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/** Reserva e devolução de vagas. É aqui que mora a regra "nunca vender acima da capacidade". */
@Repository
public class LoteRepositorio {

    private final JdbcClient jdbc;

    LoteRepositorio(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    record LoteCandidato(long id, int precoCentavos) {
    }

    record TipoParaVenda(long tipoId, long eventoId, int limitePorPedido, boolean eventoAberto) {
    }

    /**
     * Trava o evento em modo compartilhado até o fim da compra: um cancelamento em andamento
     * espera as compras terminarem, e compras que chegam depois já enxergam o evento cancelado.
     */
    Optional<TipoParaVenda> tipoParaVenda(long tipoId, Instant agora) {
        return jdbc.sql("""
                select t.id, t.evento_id, t.limite_por_pedido,
                       (e.situacao = 'PUBLICADO' and e.fim > :agora) as aberto
                  from tipo_ingresso t join evento e on e.id = t.evento_id
                 where t.id = :tipo
                   for share of e
                """)
                .param("tipo", tipoId)
                .param("agora", agora.atOffset(ZoneOffset.UTC))
                .query((rs, i) -> new TipoParaVenda(rs.getLong("id"), rs.getLong("evento_id"),
                        rs.getInt("limite_por_pedido"), rs.getBoolean("aberto")))
                .optional();
    }

    /** Lotes no período de vendas, na ordem de virada. */
    List<LoteCandidato> lotesEmVenda(long tipoId, Instant agora) {
        return jdbc.sql("""
                select id, preco_centavos from lote
                 where tipo_ingresso_id = :tipo and :agora between inicio_vendas and fim_vendas
                   and ocupados < quantidade
                 order by ordem
                """)
                .param("tipo", tipoId)
                .param("agora", agora.atOffset(ZoneOffset.UTC))
                .query((rs, i) -> new LoteCandidato(rs.getLong("id"), rs.getInt("preco_centavos")))
                .list();
    }

    /**
     * Ocupa vagas de forma atômica. O PostgreSQL trava a linha durante o UPDATE, então compradores
     * simultâneos entram em fila e cada um reavalia "ocupados + q <= quantidade" com o valor já atualizado.
     */
    boolean ocupar(long loteId, int quantidade) {
        return jdbc.sql("""
                update lote set ocupados = ocupados + :q
                 where id = :id and ocupados + :q <= quantidade
                """)
                .param("q", quantidade)
                .param("id", loteId)
                .update() == 1;
    }

    public void devolver(long loteId, int quantidade) {
        jdbc.sql("update lote set ocupados = ocupados - :q where id = :id")
                .param("q", quantidade)
                .param("id", loteId)
                .update();
    }
}

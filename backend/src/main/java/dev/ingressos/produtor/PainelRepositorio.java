package dev.ingressos.produtor;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class PainelRepositorio {

    record EventoPainel(long id, String slug, String titulo, Instant inicio, String formato, String cidade,
                        int capacidade, int vendidos, int aguardando, long receitaCentavos, int checkins,
                        boolean cancelado, int estornosPendentes, int estornados) {
    }

    record LotePainel(long id, String tipo, String lote, int precoCentavos, int quantidade, int ocupados, int vendidos) {
    }

    record Participante(String codigoIngresso, String titular, String compradorEmail, String tipo, String situacao,
                        Instant checkinEm, String codigoPedido) {
    }

    record PedidoRecente(String codigo, String comprador, String evento, int quantidade, int valorCentavos,
                         String situacao, Instant criadoEm) {
    }

    private final JdbcClient jdbc;

    PainelRepositorio(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    String nomeProdutor(long produtorId) {
        return jdbc.sql("select nome from produtor where id = :id").param("id", produtorId).query(String.class).single();
    }

    List<EventoPainel> eventos(long produtorId) {
        return jdbc.sql("""
                select e.id, e.slug, e.titulo, e.inicio, e.formato, e.cidade,
                       coalesce((select sum(l.quantidade) from lote l join tipo_ingresso t on t.id = l.tipo_ingresso_id
                                  where t.evento_id = e.id), 0) as capacidade,
                       coalesce((select sum(l.ocupados) from lote l join tipo_ingresso t on t.id = l.tipo_ingresso_id
                                  where t.evento_id = e.id), 0)
                         - coalesce((select sum(p.quantidade) from pedido p
                                      where p.evento_id = e.id and p.situacao = 'AGUARDANDO_PAGAMENTO'), 0) as vendidos,
                       coalesce((select sum(p.quantidade) from pedido p
                                  where p.evento_id = e.id and p.situacao = 'AGUARDANDO_PAGAMENTO'), 0) as aguardando,
                       coalesce((select sum((l.ocupados - coalesce((select sum(p.quantidade) from pedido p
                                                          where p.lote_id = l.id and p.situacao = 'AGUARDANDO_PAGAMENTO'), 0))
                                         * l.preco_centavos)
                                   from lote l join tipo_ingresso t on t.id = l.tipo_ingresso_id
                                  where t.evento_id = e.id), 0) as receita,
                       (select count(*) from ingresso i join pedido p on p.id = i.pedido_id
                         where p.evento_id = e.id and i.situacao = 'UTILIZADO') as checkins,
                       e.situacao = 'CANCELADO' as cancelado,
                       (select count(*) from pedido p where p.evento_id = e.id and p.situacao = 'ESTORNO_PENDENTE') as estornos_pendentes,
                       (select count(*) from pedido p where p.evento_id = e.id and p.situacao = 'ESTORNADO') as estornados
                  from evento e
                 where e.produtor_id = :produtor
                 order by e.inicio
                """)
                .param("produtor", produtorId)
                .query((rs, i) -> new EventoPainel(rs.getLong("id"), rs.getString("slug"), rs.getString("titulo"),
                        rs.getObject("inicio", OffsetDateTime.class).toInstant(), rs.getString("formato"),
                        rs.getString("cidade"), rs.getInt("capacidade"), rs.getInt("vendidos"), rs.getInt("aguardando"),
                        rs.getLong("receita"), rs.getInt("checkins"), rs.getBoolean("cancelado"),
                        rs.getInt("estornos_pendentes"), rs.getInt("estornados")))
                .list();
    }

    Optional<Long> produtorDoEvento(long eventoId) {
        return jdbc.sql("select produtor_id from evento where id = :id").param("id", eventoId).query(Long.class).optional();
    }

    List<LotePainel> lotes(long eventoId) {
        return jdbc.sql("""
                select l.id, t.nome as tipo, l.nome as lote, l.preco_centavos, l.quantidade, l.ocupados,
                       l.ocupados - coalesce((select sum(p.quantidade) from pedido p
                                               where p.lote_id = l.id and p.situacao = 'AGUARDANDO_PAGAMENTO'), 0) as vendidos
                  from lote l join tipo_ingresso t on t.id = l.tipo_ingresso_id
                 where t.evento_id = :evento
                 order by t.ordem, l.ordem
                """)
                .param("evento", eventoId)
                .query((rs, i) -> new LotePainel(rs.getLong("id"), rs.getString("tipo"), rs.getString("lote"),
                        rs.getInt("preco_centavos"), rs.getInt("quantidade"), rs.getInt("ocupados"), rs.getInt("vendidos")))
                .list();
    }

    List<Participante> participantes(long eventoId) {
        return jdbc.sql("""
                select i.codigo, i.titular_nome, p.comprador_email, t.nome as tipo, i.situacao, i.checkin_em, p.codigo as pedido
                  from ingresso i
                  join pedido p on p.id = i.pedido_id
                  join lote l on l.id = p.lote_id
                  join tipo_ingresso t on t.id = l.tipo_ingresso_id
                 where p.evento_id = :evento
                 order by i.criado_em desc
                """)
                .param("evento", eventoId)
                .query((rs, i) -> {
                    OffsetDateTime checkin = rs.getObject("checkin_em", OffsetDateTime.class);
                    return new Participante(rs.getString("codigo"), rs.getString("titular_nome"),
                            rs.getString("comprador_email"), rs.getString("tipo"), rs.getString("situacao"),
                            checkin == null ? null : checkin.toInstant(), rs.getString("pedido"));
                })
                .list();
    }

    List<PedidoRecente> pedidosRecentes(long produtorId, int limite) {
        return jdbc.sql("""
                select p.codigo, p.comprador_nome, e.titulo, p.quantidade, p.valor_centavos, p.situacao, p.criado_em
                  from pedido p join evento e on e.id = p.evento_id
                 where e.produtor_id = :produtor
                 order by p.criado_em desc limit :limite
                """)
                .param("produtor", produtorId).param("limite", limite)
                .query((rs, i) -> new PedidoRecente(rs.getString("codigo"), rs.getString("comprador_nome"),
                        rs.getString("titulo"), rs.getInt("quantidade"), rs.getInt("valor_centavos"),
                        rs.getString("situacao"), rs.getObject("criado_em", OffsetDateTime.class).toInstant()))
                .list();
    }
}

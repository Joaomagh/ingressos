package dev.ingressos.catalogo;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

@Repository
class CatalogoRepositorio {

    /** Lote vigente: o primeiro (por ordem) no período de vendas e com saldo. */
    static final String LOTE_VIGENTE = """
            select l.id, l.nome, l.preco_centavos, l.quantidade - l.ocupados as disponiveis, l.quantidade
              from lote l
             where l.tipo_ingresso_id = :tipo
               and :agora between l.inicio_vendas and l.fim_vendas
               and l.ocupados < l.quantidade
             order by l.ordem
             limit 1
            """;

    private final JdbcClient jdbc;
    private final Clock relogio;

    CatalogoRepositorio(JdbcClient jdbc, Clock relogio) {
        this.jdbc = jdbc;
        this.relogio = relogio;
    }

    List<EventoResumo> listarPublicados() {
        OffsetDateTime agora = agora();
        return jdbc.sql("""
                select e.slug, e.titulo, e.resumo, e.categoria, e.formato, e.cidade, e.uf, e.inicio, e.fim,
                       p.nome as produtor,
                       (select min(l.preco_centavos)
                          from lote l join tipo_ingresso t on t.id = l.tipo_ingresso_id
                         where t.evento_id = e.id and :agora between l.inicio_vendas and l.fim_vendas
                           and l.ocupados < l.quantidade) as preco_minimo,
                       not exists (select 1
                                     from lote l join tipo_ingresso t on t.id = l.tipo_ingresso_id
                                    where t.evento_id = e.id and :agora between l.inicio_vendas and l.fim_vendas
                                      and l.ocupados < l.quantidade) as esgotado
                  from evento e
                  join produtor p on p.id = e.produtor_id
                 where e.situacao = 'PUBLICADO' and e.fim > :agora
                 order by e.inicio
                """)
                .param("agora", agora)
                .query((rs, i) -> {
                    Integer preco = (Integer) rs.getObject("preco_minimo");
                    return new EventoResumo(
                            rs.getString("slug"), rs.getString("titulo"), rs.getString("resumo"),
                            rs.getString("categoria"), Formato.valueOf(rs.getString("formato")),
                            rs.getString("cidade"), rs.getString("uf"),
                            instante(rs, "inicio"), instante(rs, "fim"), rs.getString("produtor"),
                            preco, preco != null && preco == 0, rs.getBoolean("esgotado"));
                })
                .list();
    }

    Optional<EventoDetalhe> buscarPorSlug(String slug) {
        OffsetDateTime agora = agora();
        return jdbc.sql("""
                select e.id, e.slug, e.titulo, e.resumo, e.descricao, e.categoria, e.formato, e.local_nome,
                       e.cidade, e.uf, e.inicio, e.fim, e.situacao, p.nome as produtor
                  from evento e join produtor p on p.id = e.produtor_id
                 where e.slug = :slug
                """)
                .param("slug", slug)
                .query((rs, i) -> {
                    long id = rs.getLong("id");
                    return new EventoDetalhe(
                            id, rs.getString("slug"), rs.getString("titulo"), rs.getString("resumo"),
                            rs.getString("descricao"), rs.getString("categoria"),
                            Formato.valueOf(rs.getString("formato")), rs.getString("local_nome"),
                            rs.getString("cidade"), rs.getString("uf"),
                            instante(rs, "inicio"), instante(rs, "fim"), rs.getString("produtor"),
                            "CANCELADO".equals(rs.getString("situacao")),
                            agenda(id), tipos(id, agora));
                })
                .optional();
    }

    private List<EventoDetalhe.Atividade> agenda(long eventoId) {
        return jdbc.sql("select inicio, titulo, palestrante from atividade where evento_id = :id order by inicio")
                .param("id", eventoId)
                .query((rs, i) -> new EventoDetalhe.Atividade(
                        instante(rs, "inicio"), rs.getString("titulo"), rs.getString("palestrante")))
                .list();
    }

    private List<EventoDetalhe.TipoIngresso> tipos(long eventoId, OffsetDateTime agora) {
        return jdbc.sql("""
                select id, nome, descricao, limite_por_pedido from tipo_ingresso
                 where evento_id = :id order by ordem
                """)
                .param("id", eventoId)
                .query((rs, i) -> new EventoDetalhe.TipoIngresso(
                        rs.getLong("id"), rs.getString("nome"), rs.getString("descricao"),
                        rs.getInt("limite_por_pedido"), null))
                .list()
                .stream()
                .map(t -> new EventoDetalhe.TipoIngresso(t.id(), t.nome(), t.descricao(), t.limitePorPedido(),
                        loteVigente(t.id(), agora).orElse(null)))
                .toList();
    }

    private Optional<EventoDetalhe.LoteVigente> loteVigente(long tipoId, OffsetDateTime agora) {
        return jdbc.sql(LOTE_VIGENTE)
                .param("tipo", tipoId)
                .param("agora", agora)
                .query((rs, i) -> {
                    int disponiveis = rs.getInt("disponiveis");
                    int quantidade = rs.getInt("quantidade");
                    boolean ultimas = disponiveis <= Math.max(3, quantidade / 10);
                    return new EventoDetalhe.LoteVigente(rs.getLong("id"), rs.getString("nome"),
                            rs.getInt("preco_centavos"), disponiveis, ultimas);
                })
                .optional();
    }

    private OffsetDateTime agora() {
        return OffsetDateTime.now(relogio);
    }

    static Instant instante(ResultSet rs, String coluna) throws SQLException {
        OffsetDateTime valor = rs.getObject(coluna, OffsetDateTime.class);
        return valor == null ? null : valor.toInstant();
    }
}

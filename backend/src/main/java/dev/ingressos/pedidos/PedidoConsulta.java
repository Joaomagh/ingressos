package dev.ingressos.pedidos;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Clock;
import java.time.OffsetDateTime;
import java.util.Optional;
import java.util.UUID;

import dev.ingressos.ingressos.IngressoServico;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class PedidoConsulta {

    private final JdbcClient jdbc;
    private final IngressoServico ingressos;
    private final Clock relogio;

    PedidoConsulta(JdbcClient jdbc, IngressoServico ingressos, Clock relogio) {
        this.jdbc = jdbc;
        this.ingressos = ingressos;
        this.relogio = relogio;
    }

    /** Só devolve o pedido para quem tem o token do link. Token errado = pedido "não existe". */
    public Optional<PedidoVisao> visaoComToken(UUID id, String token) {
        if (token == null) {
            return Optional.empty();
        }
        Optional<String> real = jdbc.sql("select token_acesso from pedido where id = :id")
                .param("id", id).query(String.class).optional();
        if (real.isEmpty() || !MessageDigest.isEqual(real.get().getBytes(StandardCharsets.UTF_8),
                token.getBytes(StandardCharsets.UTF_8))) {
            return Optional.empty();
        }
        return visao(id);
    }

    public Optional<PedidoVisao> visao(UUID id) {
        return jdbc.sql("""
                select p.*, t.nome as tipo_nome, l.nome as lote_nome,
                       e.slug, e.titulo, e.inicio, e.formato, e.local_nome, e.cidade, e.uf,
                       e.situacao = 'CANCELADO' as evento_cancelado, e.motivo_cancelamento
                  from pedido p
                  join lote l on l.id = p.lote_id
                  join tipo_ingresso t on t.id = l.tipo_ingresso_id
                  join evento e on e.id = p.evento_id
                 where p.id = :id
                """)
                .param("id", id)
                .query((rs, i) -> {
                    Pedido p = PedidoRepositorio.mapear(rs, i);
                    var evento = new PedidoVisao.Evento(rs.getString("slug"), rs.getString("titulo"),
                            rs.getObject("inicio", OffsetDateTime.class).toInstant(), rs.getString("formato"),
                            rs.getString("local_nome"), rs.getString("cidade"), rs.getString("uf"),
                            rs.getBoolean("evento_cancelado"), rs.getString("motivo_cancelamento"));
                    return new PedidoVisao(p.id(), p.codigo(), p.situacao(), p.motivo(), p.expiraEm(),
                            relogio.instant(), p.quantidade(), p.valorCentavos(), p.compradorNome(),
                            p.compradorEmail(), rs.getString("tipo_nome"), rs.getString("lote_nome"), evento,
                            ingressos.doPedido(p.id()));
                })
                .optional();
    }
}

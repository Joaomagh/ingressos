package dev.ingressos.ingressos;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import dev.ingressos.comum.Codigos;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

@Service
public class IngressoServico {

    public record Ingresso(String codigo, String titularNome, String situacao, Instant checkinEm) {
    }

    private final JdbcClient jdbc;

    IngressoServico(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    /** Chamado dentro da transação que confirma o pedido. */
    public void emitir(UUID pedidoId, int quantidade, String titular) {
        for (int i = 0; i < quantidade; i++) {
            jdbc.sql("insert into ingresso (pedido_id, codigo, titular_nome) values (:p, :c, :t)")
                    .param("p", pedidoId)
                    .param("c", Codigos.codigoIngresso())
                    .param("t", titular)
                    .update();
        }
    }

    public void cancelar(UUID pedidoId) {
        jdbc.sql("update ingresso set situacao = 'CANCELADO' where pedido_id = :p and situacao = 'VALIDO'")
                .param("p", pedidoId)
                .update();
    }

    public List<Ingresso> doPedido(UUID pedidoId) {
        return jdbc.sql("select codigo, titular_nome, situacao, checkin_em from ingresso where pedido_id = :p order by id")
                .param("p", pedidoId)
                .query((rs, i) -> {
                    OffsetDateTime checkin = rs.getObject("checkin_em", OffsetDateTime.class);
                    return new Ingresso(rs.getString("codigo"), rs.getString("titular_nome"),
                            rs.getString("situacao"), checkin == null ? null : checkin.toInstant());
                })
                .list();
    }

    static OffsetDateTime odt(Instant i) {
        return i.atOffset(ZoneOffset.UTC);
    }
}

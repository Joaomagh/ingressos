package dev.ingressos.produtor;

import java.time.Clock;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

/**
 * Check-in na portaria. O UPDATE condicional garante que o mesmo ingresso não entra duas vezes,
 * mesmo com dois celulares lendo o mesmo QR ao mesmo tempo.
 */
@Service
class CheckinServico {

    enum Resultado { LIBERADO, JA_UTILIZADO, CANCELADO, NAO_ENCONTRADO }

    record Checkin(Resultado resultado, String titular, String tipo, Instant checkinEm, String mensagem) {
    }

    private final JdbcClient jdbc;
    private final Clock relogio;

    CheckinServico(JdbcClient jdbc, Clock relogio) {
        this.jdbc = jdbc;
        this.relogio = relogio;
    }

    Checkin registrar(long produtorId, long eventoId, String codigoLido) {
        String codigo = codigoLido == null ? "" : codigoLido.strip().toUpperCase();
        Instant agora = relogio.instant();
        var liberado = jdbc.sql("""
                update ingresso i set situacao = 'UTILIZADO', checkin_em = :agora
                  from pedido p, evento e, lote l, tipo_ingresso t
                 where i.codigo = :codigo and p.id = i.pedido_id and e.id = p.evento_id
                   and l.id = p.lote_id and t.id = l.tipo_ingresso_id
                   and e.id = :evento and e.produtor_id = :produtor and i.situacao = 'VALIDO'
                returning i.titular_nome, t.nome as tipo
                """)
                .param("agora", agora.atOffset(ZoneOffset.UTC))
                .param("codigo", codigo)
                .param("evento", eventoId)
                .param("produtor", produtorId)
                .query((rs, i) -> new Checkin(Resultado.LIBERADO, rs.getString("titular_nome"), rs.getString("tipo"),
                        agora, "Entrada liberada."))
                .optional();
        if (liberado.isPresent()) {
            return liberado.get();
        }
        return jdbc.sql("""
                select i.titular_nome, t.nome as tipo, i.situacao, i.checkin_em
                  from ingresso i join pedido p on p.id = i.pedido_id join evento e on e.id = p.evento_id
                  join lote l on l.id = p.lote_id join tipo_ingresso t on t.id = l.tipo_ingresso_id
                 where i.codigo = :codigo and e.id = :evento and e.produtor_id = :produtor
                """)
                .param("codigo", codigo).param("evento", eventoId).param("produtor", produtorId)
                .query((rs, i) -> {
                    OffsetDateTime quando = rs.getObject("checkin_em", OffsetDateTime.class);
                    boolean utilizado = "UTILIZADO".equals(rs.getString("situacao"));
                    return new Checkin(utilizado ? Resultado.JA_UTILIZADO : Resultado.CANCELADO,
                            rs.getString("titular_nome"), rs.getString("tipo"),
                            quando == null ? null : quando.toInstant(),
                            utilizado ? "Este ingresso já entrou." : "Ingresso cancelado (pedido estornado).");
                })
                .optional()
                .orElse(new Checkin(Resultado.NAO_ENCONTRADO, null, null, null,
                        "Ingresso não encontrado para este evento."));
    }
}

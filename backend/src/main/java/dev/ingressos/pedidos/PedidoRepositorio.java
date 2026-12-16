package dev.ingressos.pedidos;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

/**
 * Acesso ao pedido com SQL explícito. Toda mudança de situação é um UPDATE condicional
 * ("WHERE situacao = :esperada"): quando dois processos disputam o mesmo pedido, só um vence.
 */
@Repository
public class PedidoRepositorio {

    private final JdbcClient jdbc;

    PedidoRepositorio(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    void inserir(Pedido p, String chaveIdempotencia) {
        jdbc.sql("""
                insert into pedido (id, codigo, token_acesso, evento_id, lote_id, quantidade, valor_centavos,
                                    comprador_nome, comprador_email, situacao, expira_em, chave_idempotencia, criado_em, atualizado_em)
                values (:id, :codigo, :token, :evento, :lote, :qtd, :valor, :nome, :email, :situacao, :expira, :chave, :agora, :agora)
                """)
                .param("id", p.id())
                .param("codigo", p.codigo())
                .param("token", p.tokenAcesso())
                .param("evento", p.eventoId())
                .param("lote", p.loteId())
                .param("qtd", p.quantidade())
                .param("valor", p.valorCentavos())
                .param("nome", p.compradorNome())
                .param("email", p.compradorEmail())
                .param("situacao", p.situacao().name())
                .param("expira", odt(p.expiraEm()))
                .param("chave", chaveIdempotencia)
                .param("agora", odt(p.criadoEm()))
                .update();
    }

    public Optional<Pedido> buscar(UUID id) {
        return jdbc.sql("select * from pedido where id = :id").param("id", id).query(PedidoRepositorio::mapear).optional();
    }

    Optional<Pedido> buscarPorChave(String chave) {
        return jdbc.sql("select * from pedido where chave_idempotencia = :chave")
                .param("chave", chave).query(PedidoRepositorio::mapear).optional();
    }

    public Optional<Pedido> buscarPorPagamento(String pagamentoId) {
        return jdbc.sql("select * from pedido where pagamento_id = :pag")
                .param("pag", pagamentoId).query(PedidoRepositorio::mapear).optional();
    }

    /** Transição condicional. Devolve true só para quem efetivamente mudou a situação. */
    public boolean transicionar(UUID id, SituacaoPedido de, SituacaoPedido para, String motivo, Instant agora) {
        return jdbc.sql("""
                update pedido set situacao = :para, motivo = coalesce(:motivo, motivo), atualizado_em = :agora
                 where id = :id and situacao = :de
                """)
                .param("para", para.name())
                .param("motivo", motivo)
                .param("agora", odt(agora))
                .param("id", id)
                .param("de", de.name())
                .update() == 1;
    }

    public void registrarPagamento(UUID id, String pagamentoId, Instant agora) {
        jdbc.sql("""
                update pedido set pagamento_id = :pag, tentativas_pagamento = tentativas_pagamento + 1, atualizado_em = :agora
                 where id = :id and pagamento_id is null
                """)
                .param("pag", pagamentoId).param("agora", odt(agora)).param("id", id).update();
    }

    public void registrarFalhaPagamento(UUID id, Instant agora) {
        jdbc.sql("update pedido set tentativas_pagamento = tentativas_pagamento + 1, atualizado_em = :agora where id = :id")
                .param("agora", odt(agora)).param("id", id).update();
    }

    public List<UUID> vencidos(Instant agora, int limite) {
        return jdbc.sql("""
                select id from pedido where situacao = 'AGUARDANDO_PAGAMENTO' and expira_em < :agora
                 order by expira_em limit :limite
                """)
                .param("agora", odt(agora)).param("limite", limite)
                .query(UUID.class).list();
    }

    public List<UUID> semPagamentoCriado(Instant agora, int limite) {
        return jdbc.sql("""
                select id from pedido where situacao = 'AGUARDANDO_PAGAMENTO' and pagamento_id is null
                   and valor_centavos > 0 and expira_em > :agora
                 order by criado_em limit :limite
                """)
                .param("agora", odt(agora)).param("limite", limite)
                .query(UUID.class).list();
    }

    /** Pedidos cujo pagamento pode ter sido decidido sem o webhook chegar. */
    public List<Pedido> paraReconciliar(Instant criadosAntesDe, Instant expiradosDepoisDe, int limite) {
        return jdbc.sql("""
                select * from pedido
                 where pagamento_id is not null
                   and ((situacao = 'AGUARDANDO_PAGAMENTO' and criado_em < :antes)
                     or (situacao in ('EXPIRADO', 'CANCELADO') and atualizado_em > :depois))
                 order by atualizado_em limit :limite
                """)
                .param("antes", odt(criadosAntesDe)).param("depois", odt(expiradosDepoisDe)).param("limite", limite)
                .query(PedidoRepositorio::mapear).list();
    }

    public List<Pedido> comEstornoPendente(int limite) {
        return jdbc.sql("select * from pedido where situacao = 'ESTORNO_PENDENTE' order by atualizado_em limit :limite")
                .param("limite", limite).query(PedidoRepositorio::mapear).list();
    }

    static Pedido mapear(ResultSet rs, int linha) throws SQLException {
        return new Pedido(
                rs.getObject("id", UUID.class),
                rs.getString("codigo"),
                rs.getString("token_acesso"),
                rs.getLong("evento_id"),
                rs.getLong("lote_id"),
                rs.getInt("quantidade"),
                rs.getInt("valor_centavos"),
                rs.getString("comprador_nome"),
                rs.getString("comprador_email"),
                SituacaoPedido.valueOf(rs.getString("situacao")),
                instante(rs, "expira_em"),
                rs.getString("pagamento_id"),
                rs.getString("motivo"),
                instante(rs, "criado_em"));
    }

    private static Instant instante(ResultSet rs, String coluna) throws SQLException {
        OffsetDateTime v = rs.getObject(coluna, OffsetDateTime.class);
        return v == null ? null : v.toInstant();
    }

    static OffsetDateTime odt(Instant instante) {
        return instante == null ? null : instante.atOffset(ZoneOffset.UTC);
    }
}

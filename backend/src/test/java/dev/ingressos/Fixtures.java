package dev.ingressos;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.UUID;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;

/** Cria eventos isolados por teste, sem depender dos dados de demonstração. */
@Component
public class Fixtures {

    private final JdbcClient jdbc;

    public Fixtures(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public record Cenario(long eventoId, long tipoId, long[] lotes) {
    }

    /** Um evento com um tipo de ingresso e lotes na ordem dada (preço, quantidade). */
    public Cenario evento(int limitePorPedido, int[]... lotes) {
        Instant agora = Instant.now();
        String slug = "teste-" + UUID.randomUUID();
        long eventoId = jdbc.sql("""
                insert into evento (produtor_id, slug, titulo, resumo, descricao, categoria, formato, inicio, fim)
                values (1, :slug, 'Evento de teste', 'Resumo', 'Descrição', 'Teste', 'ONLINE', :inicio, :fim)
                returning id
                """)
                .param("slug", slug)
                .param("inicio", agora.plus(10, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                .param("fim", agora.plus(11, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                .query(Long.class).single();
        long tipoId = jdbc.sql("""
                insert into tipo_ingresso (evento_id, nome, ordem, limite_por_pedido)
                values (:evento, 'Inscrição', 1, :limite) returning id
                """)
                .param("evento", eventoId).param("limite", limitePorPedido)
                .query(Long.class).single();
        long[] ids = new long[lotes.length];
        for (int i = 0; i < lotes.length; i++) {
            ids[i] = jdbc.sql("""
                    insert into lote (tipo_ingresso_id, nome, ordem, preco_centavos, quantidade, inicio_vendas, fim_vendas)
                    values (:tipo, :nome, :ordem, :preco, :qtd, :inicio, :fim) returning id
                    """)
                    .param("tipo", tipoId).param("nome", (i + 1) + "º lote").param("ordem", i + 1)
                    .param("preco", lotes[i][0]).param("qtd", lotes[i][1])
                    .param("inicio", agora.minus(1, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                    .param("fim", agora.plus(9, ChronoUnit.DAYS).atOffset(ZoneOffset.UTC))
                    .query(Long.class).single();
        }
        return new Cenario(eventoId, tipoId, ids);
    }

    public int ocupados(long loteId) {
        return jdbc.sql("select ocupados from lote where id = :id").param("id", loteId).query(Integer.class).single();
    }

    public String situacao(UUID pedidoId) {
        return jdbc.sql("select situacao from pedido where id = :id").param("id", pedidoId).query(String.class).single();
    }

    public int ingressos(UUID pedidoId) {
        return jdbc.sql("select count(*) from ingresso where pedido_id = :id and situacao <> 'CANCELADO'")
                .param("id", pedidoId).query(Integer.class).single();
    }

    public void envelhecer(UUID pedidoId) {
        jdbc.sql("update pedido set criado_em = now() - interval '5 minutes' where id = :id").param("id", pedidoId).update();
    }

    public void vencerPrazo(UUID pedidoId) {
        jdbc.sql("update pedido set expira_em = now() - interval '1 minute' where id = :id").param("id", pedidoId).update();
    }
}

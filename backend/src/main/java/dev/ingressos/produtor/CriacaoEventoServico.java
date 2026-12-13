package dev.ingressos.produtor;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;

import dev.ingressos.catalogo.Formato;
import dev.ingressos.comum.NegocioException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Grava o evento inteiro (atividades, tipos e lotes) em uma transação: ou publica tudo ou nada. */
@Service
public class CriacaoEventoServico {

    public record Criado(long id, String slug) {
    }

    private final JdbcClient jdbc;
    private final Clock relogio;

    CriacaoEventoServico(JdbcClient jdbc, Clock relogio) {
        this.jdbc = jdbc;
        this.relogio = relogio;
    }

    @Transactional
    public Criado criar(long produtorId, NovoEvento novo) {
        Instant agora = relogio.instant();
        if (!novo.inicio().isAfter(agora.plus(Duration.ofHours(1)))) {
            throw new NegocioException(HttpStatus.UNPROCESSABLE_CONTENT, "DATA_INVALIDA",
                    "O evento precisa começar daqui a pelo menos 1 hora.");
        }
        boolean online = novo.formato() == Formato.ONLINE;
        String slug = slugLivre(slug(novo.titulo()));

        long eventoId = jdbc.sql("""
                insert into evento (produtor_id, slug, titulo, resumo, descricao, categoria, formato,
                                    local_nome, cidade, uf, inicio, fim)
                values (:produtor, :slug, :titulo, :resumo, :descricao, :categoria, :formato,
                        :local, :cidade, :uf, :inicio, :fim)
                returning id
                """)
                .param("produtor", produtorId).param("slug", slug)
                .param("titulo", novo.titulo().strip()).param("resumo", novo.resumo().strip())
                .param("descricao", novo.descricao().strip()).param("categoria", novo.categoria().strip())
                .param("formato", novo.formato().name())
                .param("local", online ? null : vazioComoNulo(novo.localNome()))
                .param("cidade", online ? null : vazioComoNulo(novo.cidade()))
                .param("uf", online ? null : novo.uf())
                .param("inicio", novo.inicio().atOffset(java.time.ZoneOffset.UTC))
                .param("fim", novo.fim().atOffset(java.time.ZoneOffset.UTC))
                .query(Long.class).single();

        for (var a : nuloComoVazio(novo.atividades())) {
            jdbc.sql("insert into atividade (evento_id, inicio, titulo, palestrante) values (:evento, :inicio, :titulo, :palestrante)")
                    .param("evento", eventoId).param("inicio", a.inicio().atOffset(java.time.ZoneOffset.UTC))
                    .param("titulo", a.titulo().strip()).param("palestrante", vazioComoNulo(a.palestrante()))
                    .update();
        }

        // Todos os lotes ficam no ar até o início do evento; o vigente é o primeiro, pela ordem, que ainda tem vaga.
        var abertura = agora.atOffset(java.time.ZoneOffset.UTC);
        var encerramento = novo.inicio().atOffset(java.time.ZoneOffset.UTC);
        int ordemTipo = 0;
        for (var t : novo.tipos()) {
            long tipoId = jdbc.sql("""
                    insert into tipo_ingresso (evento_id, nome, descricao, ordem, limite_por_pedido)
                    values (:evento, :nome, :descricao, :ordem, :limite) returning id
                    """)
                    .param("evento", eventoId).param("nome", t.nome().strip()).param("descricao", vazioComoNulo(t.descricao()))
                    .param("ordem", ++ordemTipo).param("limite", t.limitePorPedido())
                    .query(Long.class).single();
            int ordemLote = 0;
            for (var l : t.lotes()) {
                jdbc.sql("""
                        insert into lote (tipo_ingresso_id, nome, ordem, preco_centavos, quantidade, inicio_vendas, fim_vendas)
                        values (:tipo, :nome, :ordem, :preco, :quantidade, :abertura, :encerramento)
                        """)
                        .param("tipo", tipoId).param("nome", l.nome().strip()).param("ordem", ++ordemLote)
                        .param("preco", l.precoCentavos()).param("quantidade", l.quantidade())
                        .param("abertura", abertura).param("encerramento", encerramento)
                        .update();
            }
        }
        return new Criado(eventoId, slug);
    }

    /** "Café & Código: Edição #3" → "cafe-codigo-edicao-3". */
    static String slug(String titulo) {
        String semAcento = Normalizer.normalize(titulo, Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        String base = semAcento.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.length() > 100) base = base.substring(0, 100).replaceAll("-$", "");
        return base.isEmpty() ? "evento" : base;
    }

    private String slugLivre(String base) {
        List<String> usados = jdbc.sql("select slug from evento where slug = :base or slug like :prefixo")
                .param("base", base).param("prefixo", base + "-%").query(String.class).list();
        if (!usados.contains(base)) return base;
        for (int n = 2; ; n++) {
            String candidato = base + "-" + n;
            if (!usados.contains(candidato)) return candidato;
        }
    }

    private static String vazioComoNulo(String valor) {
        return valor == null || valor.isBlank() ? null : valor.strip();
    }

    private static <T> List<T> nuloComoVazio(List<T> lista) {
        return lista == null ? List.of() : lista;
    }
}

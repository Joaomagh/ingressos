package dev.ingressos.produtor;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Login de DEMONSTRAÇÃO: um clique e o visitante entra como o produtor de exemplo.
 * Login real (cadastro de produtor) fica para depois do MVP.
 */
@RestController
class AuthController {

    static final long PRODUTOR_DEMO = 1L;
    private static final Duration VALIDADE = Duration.ofHours(8);

    record Sessao(String token, Instant expiraEm, String produtor) {
    }

    private final JwtEncoder encoder;
    private final PainelRepositorio painel;
    private final Clock relogio;

    AuthController(JwtEncoder encoder, PainelRepositorio painel, Clock relogio) {
        this.encoder = encoder;
        this.painel = painel;
        this.relogio = relogio;
    }

    @PostMapping("/api/auth/demo-produtor")
    Sessao entrarComoDemo() {
        Instant agora = relogio.instant();
        Instant expira = agora.plus(VALIDADE);
        var claims = JwtClaimsSet.builder()
                .issuer("ingressos")
                .subject("produtor:" + PRODUTOR_DEMO)
                .claim("produtor_id", PRODUTOR_DEMO)
                .claim("demo", true)
                .issuedAt(agora)
                .expiresAt(expira)
                .build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
        return new Sessao(token, expira, painel.nomeProdutor(PRODUTOR_DEMO));
    }
}

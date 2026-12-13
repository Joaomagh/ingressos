package dev.ingressos.catalogo;

import java.util.List;

import dev.ingressos.comum.NegocioException;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/eventos")
class CatalogoController {

    private final CatalogoRepositorio repositorio;

    CatalogoController(CatalogoRepositorio repositorio) {
        this.repositorio = repositorio;
    }

    @GetMapping
    List<EventoResumo> listar() {
        return repositorio.listarPublicados();
    }

    @GetMapping("/{slug}")
    EventoDetalhe detalhar(@PathVariable String slug) {
        return repositorio.buscarPorSlug(slug)
                .orElseThrow(() -> NegocioException.naoEncontrado("Evento não encontrado."));
    }
}

package br.com.projetoadv.historico;

import br.com.projetoadv.model.Historico;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.HistoricoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.util.List;

import static br.com.projetoadv.config.Erro.proibido;

/**
 * Consulta do historico de alteracoes (somente leitura).
 * Na ficha do cliente/processo todos veem; o historico geral do escritorio e so do gestor.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/historico")
public class HistoricoController {

    static final int POR_PAGINA = 50;

    public record HistoricoDto(Long id, LocalDateTime quando, Long usuarioId, String usuarioNome, String acao,
                               String entidade, Long entidadeId, String descricao, String detalhes,
                               Long clienteId, Long processoId) {
        static HistoricoDto de(Historico h) {
            return new HistoricoDto(h.getId(), h.getQuando(), h.getUsuarioId(), h.getUsuarioNome(), h.getAcao(),
                    h.getEntidade(), h.getEntidadeId(), h.getDescricao(), h.getDetalhes(), h.getClienteId(), h.getProcessoId());
        }
    }

    private final HistoricoRepository historico;

    /** antes = id do ultimo item ja exibido (para "carregar mais"). */
    @GetMapping
    @Transactional(readOnly = true)
    public List<HistoricoDto> listar(@RequestParam(required = false) Long clienteId,
                                     @RequestParam(required = false) Long processoId,
                                     @RequestParam(required = false) Long usuarioId,
                                     @RequestParam(required = false) String entidade,
                                     @RequestParam(required = false) Long antes,
                                     Usuario eu) {
        if (clienteId == null && processoId == null && !eu.isGestor()) {
            throw proibido("Somente o gestor vê o histórico geral do escritório.");
        }
        String tipo = entidade == null || entidade.isBlank() ? null : entidade;
        return historico.buscar(clienteId, processoId, usuarioId, tipo, antes, PageRequest.ofSize(POR_PAGINA))
                .stream().map(HistoricoDto::de).toList();
    }
}

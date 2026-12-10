package br.com.projetoadv.agenda;

import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.Evento;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.EventoRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/** Agenda do escritorio: atividades por periodo, com CRUD e marcacao de concluida. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/agenda")
public class AgendaController {

    public record AtividadeRequest(
            @NotBlank(message = "Informe o título") @Size(max = 200) String titulo,
            @NotNull(message = "Informe o tipo") Evento.Tipo tipo,
            @NotNull(message = "Informe a data e o horário") LocalDateTime inicio,
            LocalDateTime fim,
            @Size(max = 200) String local,
            @Size(max = 2000) String descricao,
            Long responsavelId,
            Long processoId,
            Long clienteId) {}

    public record ConcluirRequest(boolean concluido) {}

    /** Atividade sem horario de termino ocupa este tempo na agenda do responsavel. */
    public static final int DURACAO_PADRAO_MIN = 60;
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private final EventoRepository eventos;
    private final Vinculos vinculos;

    /** Atividades entre as datas (inclusive). Ex.: /api/agenda?de=2026-12-01&ate=2026-12-31&responsavel=3 */
    @GetMapping
    @Transactional(readOnly = true)
    public List<AtividadeDto> listar(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate de,
                                     @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate ate,
                                     @RequestParam(required = false) Long responsavel) {
        if (ate.isBefore(de) || ChronoUnit.DAYS.between(de, ate) > 62) throw invalido("Período inválido (máximo de 62 dias).");
        var inicio = de.atStartOfDay();
        var fim = ate.plusDays(1).atStartOfDay();
        var lista = responsavel == null
                ? eventos.findByInicioGreaterThanEqualAndInicioLessThanOrderByInicioAsc(inicio, fim)
                : eventos.findByResponsavelIdAndInicioGreaterThanEqualAndInicioLessThanOrderByInicioAsc(responsavel, inicio, fim);
        return lista.stream().map(AtividadeDto::de).toList();
    }

    /** Agenda completa de um cliente (aba "Agenda" da ficha). */
    @GetMapping("/cliente/{clienteId}")
    @Transactional(readOnly = true)
    public List<AtividadeDto> doCliente(@PathVariable Long clienteId) {
        return eventos.doCliente(clienteId).stream().map(AtividadeDto::de).toList();
    }

    @GetMapping("/{id:\\d+}")
    @Transactional(readOnly = true)
    public AtividadeDto buscar(@PathVariable Long id) {
        return AtividadeDto.de(encontrar(id));
    }

    @PostMapping
    @Transactional
    public AtividadeDto criar(@Valid @RequestBody AtividadeRequest req, Usuario eu) {
        var e = new Evento(req.titulo(), req.tipo(), req.inicio(), null, null);
        e.setCriadoPor(eu);
        aplicar(e, req);
        return AtividadeDto.de(eventos.save(e));
    }

    @PutMapping("/{id}")
    @Transactional
    public AtividadeDto atualizar(@PathVariable Long id, @Valid @RequestBody AtividadeRequest req) {
        var e = encontrar(id);
        aplicar(e, req);
        return AtividadeDto.de(e);
    }

    /** Marca/desmarca como concluida (checkbox da agenda do dia). */
    @PatchMapping("/{id}/concluido")
    @Transactional
    public AtividadeDto concluir(@PathVariable Long id, @RequestBody ConcluirRequest req) {
        var e = encontrar(id);
        e.setConcluido(req.concluido());
        return AtividadeDto.de(e);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        eventos.delete(encontrar(id));
        return ResponseEntity.noContent().build();
    }

    private void aplicar(Evento e, AtividadeRequest req) {
        if (req.fim() != null && !req.fim().isAfter(req.inicio())) throw invalido("O horário de término deve ser depois do início.");
        verificarChoque(e, req);
        var cliente = vinculos.clienteOpcional(req.clienteId());
        var processo = vinculos.processoDoCliente(req.processoId(), cliente);
        e.setTitulo(req.titulo().trim());
        e.setTipo(req.tipo());
        e.setInicio(req.inicio());
        e.setFim(req.fim());
        e.setLocal(texto(req.local()));
        e.setDescricao(texto(req.descricao()));
        e.setResponsavel(vinculos.usuarioOpcional(req.responsavelId(), "Responsável não encontrado."));
        e.setProcesso(processo);
        e.setCliente(cliente != null || processo == null ? cliente : processo.getCliente()); // processo escolhido: o cliente vem dele
    }

    /**
     * A mesma pessoa nao pode ter duas atividades no mesmo horario.
     * Atividades do tipo Prazo sao so marcacoes de vencimento e nao ocupam horario.
     */
    private void verificarChoque(Evento atual, AtividadeRequest req) {
        if (req.responsavelId() == null || req.tipo() == Evento.Tipo.PRAZO) return;
        var inicio = req.inicio();
        var fim = fimEfetivo(inicio, req.fim());
        eventos.findByResponsavelIdAndInicioGreaterThanEqualAndInicioLessThanOrderByInicioAsc(req.responsavelId(), inicio.minusDays(1), fim)
                .stream()
                .filter(o -> !o.getId().equals(atual.getId()) && o.getTipo() != Evento.Tipo.PRAZO)
                .filter(o -> o.getInicio().isBefore(fim) && inicio.isBefore(fimEfetivo(o.getInicio(), o.getFim())))
                .findFirst()
                .ifPresent(o -> {
                    var nome = o.getResponsavel() == null ? "O responsável" : o.getResponsavel().getNome();
                    throw conflito("Choque de horário: " + nome + " já tem \"" + o.getTitulo() + "\" das "
                            + o.getInicio().format(HORA) + " às " + fimEfetivo(o.getInicio(), o.getFim()).format(HORA)
                            + ". Escolha um horário livre.");
                });
    }

    private static LocalDateTime fimEfetivo(LocalDateTime inicio, LocalDateTime fim) {
        return fim != null && fim.isAfter(inicio) ? fim : inicio.plusMinutes(DURACAO_PADRAO_MIN);
    }

    private Evento encontrar(Long id) {
        return eventos.findById(id).orElseThrow(() -> naoEncontrado("Atividade não encontrada."));
    }
}

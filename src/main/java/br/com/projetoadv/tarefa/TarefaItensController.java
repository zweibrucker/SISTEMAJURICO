package br.com.projetoadv.tarefa;

import br.com.projetoadv.arquivo.Armazenamento;
import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.*;
import br.com.projetoadv.repository.SubTarefaRepository;
import br.com.projetoadv.repository.TarefaAnexoRepository;
import br.com.projetoadv.repository.TarefaComentarioRepository;
import br.com.projetoadv.repository.TarefaRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.config.Erro.*;

/** Itens de uma tarefa: subtarefas (checklist), comentarios (chat) e anexos. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/tarefas/{tarefaId:\\d+}")
public class TarefaItensController {

    // ----- DTOs -----
    public record SubtarefaDto(Long id, String titulo, boolean concluida) {
        static SubtarefaDto de(SubTarefa s) { return new SubtarefaDto(s.getId(), s.getTitulo(), s.isConcluida()); }
    }

    public record ComentarioDto(Long id, String texto, Long autorId, String autorNome, LocalDateTime criadoEm, boolean meu) {
        static ComentarioDto de(TarefaComentario c, Usuario eu) {
            var a = c.getAutor();
            return new ComentarioDto(c.getId(), c.getTexto(), a == null ? null : a.getId(), a == null ? "Usuário removido" : a.getNome(),
                    c.getCriadoEm(), eu != null && a != null && a.getId().equals(eu.getId()));
        }
    }

    public record AnexoDto(Long id, String nome, String tipoConteudo, long tamanho, String enviadoPorNome,
                           LocalDateTime enviadoEm, boolean visualizavel) {
        static AnexoDto de(TarefaAnexo a) {
            var u = a.getEnviadoPor();
            return new AnexoDto(a.getId(), a.getNomeOriginal(), a.getTipoConteudo(), a.getTamanho(),
                    u == null ? null : u.getNome(), a.getEnviadoEm(), Armazenamento.visualizavel(a.getTipoConteudo()));
        }
    }

    public record SubtarefaRequest(@NotBlank(message = "Descreva a subtarefa") @Size(max = 200) String titulo) {}

    public record SubtarefaAlteracao(Boolean concluida, @Size(max = 200) String titulo) {}

    public record ComentarioRequest(@NotBlank(message = "Escreva uma mensagem") @Size(max = 4000, message = "Mensagem muito longa") String texto) {}

    private final TarefaRepository tarefas;
    private final SubTarefaRepository subtarefas;
    private final TarefaComentarioRepository comentarios;
    private final TarefaAnexoRepository anexos;
    private final Vinculos vinculos;
    private final Armazenamento armazenamento;

    // ----- Subtarefas -----
    @PostMapping("/subtarefas")
    @Transactional
    public SubtarefaDto novaSubtarefa(@PathVariable Long tarefaId, @Valid @RequestBody SubtarefaRequest req) {
        var t = tarefa(tarefaId);
        return SubtarefaDto.de(subtarefas.save(new SubTarefa(t, req.titulo().trim(), subtarefas.maiorOrdem(tarefaId) + 1)));
    }

    @PatchMapping("/subtarefas/{id}")
    @Transactional
    public SubtarefaDto alterarSubtarefa(@PathVariable Long tarefaId, @PathVariable Long id, @Valid @RequestBody SubtarefaAlteracao req) {
        var s = subtarefa(tarefaId, id);
        if (req.concluida() != null) s.setConcluida(req.concluida());
        if (req.titulo() != null && !req.titulo().isBlank()) s.setTitulo(req.titulo().trim());
        return SubtarefaDto.de(s);
    }

    @DeleteMapping("/subtarefas/{id}")
    @Transactional
    public ResponseEntity<Void> excluirSubtarefa(@PathVariable Long tarefaId, @PathVariable Long id) {
        subtarefas.delete(subtarefa(tarefaId, id));
        return ResponseEntity.noContent().build();
    }

    // ----- Comentarios (chat) -----
    @GetMapping("/comentarios")
    @Transactional(readOnly = true)
    public List<ComentarioDto> comentarios(@PathVariable Long tarefaId, Usuario eu) {
        tarefa(tarefaId);
        return comentarios.findByTarefaIdOrderByCriadoEmAscIdAsc(tarefaId).stream().map(c -> ComentarioDto.de(c, eu)).toList();
    }

    @PostMapping("/comentarios")
    @Transactional
    public ComentarioDto comentar(@PathVariable Long tarefaId, @Valid @RequestBody ComentarioRequest req,
                                  Usuario eu) {
        return ComentarioDto.de(comentarios.save(new TarefaComentario(tarefa(tarefaId), eu, req.texto().strip())), eu);
    }

    /** So o autor da mensagem ou um gestor. */
    @DeleteMapping("/comentarios/{id}")
    @Transactional
    public ResponseEntity<Void> excluirComentario(@PathVariable Long tarefaId, @PathVariable Long id,
                                                  Usuario eu) {
        var c = comentarios.findById(id).filter(x -> x.getTarefa().getId().equals(tarefaId))
                .orElseThrow(() -> naoEncontrado("Mensagem não encontrada."));
        boolean autor = eu != null && c.getAutor() != null && c.getAutor().getId().equals(eu.getId());
        if (!autor && (eu == null || !eu.isGestor())) {
            throw proibido("Você só pode apagar as suas mensagens.");
        }
        comentarios.delete(c);
        return ResponseEntity.noContent().build();
    }

    // ----- Anexos -----
    @PostMapping(value = "/anexos", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public AnexoDto enviar(@PathVariable Long tarefaId, @RequestParam("arquivo") MultipartFile arquivo,
                           Usuario eu) {
        var t = tarefa(tarefaId);
        var r = armazenamento.salvar(arquivo);
        try {
            return AnexoDto.de(anexos.saveAndFlush(new TarefaAnexo(t, r.nomeOriginal(), r.nomeArmazenado(), r.tipoConteudo(), r.tamanho(),
                    eu)));
        } catch (RuntimeException e) {
            armazenamento.apagar(r.nomeArmazenado());
            throw e;
        }
    }

    @GetMapping("/anexos/{id}/arquivo")
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> arquivo(@PathVariable Long tarefaId, @PathVariable Long id,
                                            @RequestParam(defaultValue = "false") boolean baixar) {
        var a = anexo(tarefaId, id);
        return armazenamento.resposta(a.getNomeArmazenado(), a.getNomeOriginal(), a.getTipoConteudo(), a.getTamanho(), baixar);
    }

    @DeleteMapping("/anexos/{id}")
    @Transactional
    public ResponseEntity<Void> excluirAnexo(@PathVariable Long tarefaId, @PathVariable Long id) {
        var a = anexo(tarefaId, id);
        anexos.delete(a);
        anexos.flush();
        armazenamento.apagar(a.getNomeArmazenado());
        return ResponseEntity.noContent().build();
    }

    // ------------------------------------------------------------------
    private Tarefa tarefa(Long id) {
        return tarefas.findById(id).orElseThrow(() -> naoEncontrado("Tarefa não encontrada."));
    }

    private SubTarefa subtarefa(Long tarefaId, Long id) {
        return subtarefas.findById(id).filter(s -> s.getTarefa().getId().equals(tarefaId))
                .orElseThrow(() -> naoEncontrado("Subtarefa não encontrada."));
    }

    private TarefaAnexo anexo(Long tarefaId, Long id) {
        return anexos.findById(id).filter(a -> a.getTarefa().getId().equals(tarefaId))
                .orElseThrow(() -> naoEncontrado("Arquivo não encontrado."));
    }
}

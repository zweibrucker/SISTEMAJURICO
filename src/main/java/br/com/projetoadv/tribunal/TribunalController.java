package br.com.projetoadv.tribunal;

import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.Movimentacao;
import br.com.projetoadv.model.Publicacao;
import br.com.projetoadv.repository.MovimentacaoRepository;
import br.com.projetoadv.repository.PublicacaoRepository;
import br.com.projetoadv.repository.TarefaRepository;
import br.com.projetoadv.prazo.CalendarioForense;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static br.com.projetoadv.config.Erro.*;

/**
 * Intimacoes (DJEN) e movimentacoes (DataJud).
 * A chave do DataJud so o gestor altera (regra no SecurityConfig).
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/tribunais")
public class TribunalController {

    public record IntimacaoDto(Long id, LocalDate data, String tribunal, String tipo, String orgao, String numeroProcesso,
                               Long processoId, String clienteNome, String advogadoNome, String texto, String link,
                               Long advogadoId, boolean lida, Long tarefaId, LocalDate tarefaPrazoFatal) {
        static IntimacaoDto de(Publicacao p) {
            var proc = p.getProcesso();
            var adv = p.getAdvogado();
            var tarefa = p.getTarefa();
            return new IntimacaoDto(p.getId(), p.getData(), p.getTribunal(), p.getTipo(), p.getOrgao(), p.getNumeroProcesso(),
                    proc == null ? null : proc.getId(), proc == null ? null : proc.getCliente().getNome(),
                    adv == null ? null : adv.getNome(), p.getTexto(), p.getLink(), adv == null ? null : adv.getId(), p.isLida(),
                    tarefa == null ? null : tarefa.getId(), tarefa == null ? null : tarefa.getPrazoFatal());
        }
    }

    public record MovimentacaoDto(Long id, LocalDateTime dataHora, Integer codigo, String nome, String complemento, boolean lida) {
        static MovimentacaoDto de(Movimentacao m) {
            return new MovimentacaoDto(m.getId(), m.getDataHora(), m.getCodigo(), m.getNome(), m.getComplemento(), m.isLida());
        }
    }

    /**
     * Contagem do prazo de uma intimacao do DJEN (Lei 11.419/2006, art. 4o, paragrafos 3o e 4o):
     * publicada no 1o dia util apos a disponibilizacao; o prazo comeca no 1o dia util apos a publicacao.
     * O prazo final (meta) fica 2 dias uteis antes do vencimento.
     */
    public record Contagem(LocalDate disponibilizada, LocalDate publicada, LocalDate inicio, LocalDate vencimento,
                           LocalDate prazoFinal, int dias, List<CalendarioForense.DiaNaoUtil> naoUteis) {}

    public record TarefaVinculo(Long tarefaId) {}
    public record ChaveRequest(String chave) {}
    public record LidaRequest(boolean lida) {}

    private final Tribunais tribunais;
    private final PublicacaoRepository publicacoes;
    private final MovimentacaoRepository movimentacoes;
    private final Vinculos vinculos;
    private final CalendarioForense calendario;
    private final TarefaRepository tarefas;

    @GetMapping("/status")
    public Tribunais.Status status() {
        return tribunais.status();
    }

    /** Consulta agora o DJEN e o DataJud (pode levar alguns segundos por processo). */
    @PostMapping("/atualizar")
    public Tribunais.Resultado atualizar() {
        try {
            return tribunais.atualizar();
        } catch (Tribunais.JaAtualizando e) {
            throw conflito("Já existe uma consulta aos tribunais em andamento. Aguarde alguns instantes.");
        }
    }

    @PutMapping("/chave")
    public Tribunais.Status chave(@RequestBody ChaveRequest r) {
        tribunais.definirChave(r.chave());
        return tribunais.status();
    }

    /** ?todas=true inclui as ja lidas (ultimas 200). */
    @GetMapping("/intimacoes")
    @Transactional(readOnly = true)
    public List<IntimacaoDto> intimacoes(@RequestParam(defaultValue = "false") boolean todas) {
        var lista = todas ? publicacoes.findTop200ByOrderByDataDescIdDesc() : publicacoes.findByLidaFalseOrderByDataDesc();
        return lista.stream().map(IntimacaoDto::de).toList();
    }

    @PatchMapping("/intimacoes/{id:\\d+}")
    @Transactional
    public IntimacaoDto marcar(@PathVariable Long id, @RequestBody LidaRequest r) {
        var p = encontrar(id);
        p.setLida(r.lida());
        return IntimacaoDto.de(p);
    }

    @GetMapping("/intimacoes/{id:\\d+}/contagem")
    @Transactional(readOnly = true)
    public Contagem contagem(@PathVariable Long id, @RequestParam(defaultValue = "15") int dias) {
        if (dias < 1 || dias > 365) throw invalido("Informe de 1 a 365 dias úteis.");
        var p = encontrar(id);
        var cal = calendario.carregar();
        var publicada = cal.somar(p.getData(), 1);
        var inicio = cal.somar(publicada, 1);
        var vencimento = cal.somar(publicada, dias);
        var meta = cal.somar(vencimento, -2);
        var naoUteis = new java.util.ArrayList<CalendarioForense.DiaNaoUtil>();
        for (var d = p.getData().plusDays(1); !d.isAfter(vencimento); d = d.plusDays(1)) cal.motivo(d).ifPresent(naoUteis::add);
        return new Contagem(p.getData(), publicada, inicio, vencimento, meta.isBefore(inicio) ? inicio : meta, dias, naoUteis);
    }

    /** Liga a intimacao a tarefa de prazo criada para ela e marca como lida. */
    @PutMapping("/intimacoes/{id:\\d+}/tarefa")
    @Transactional
    public IntimacaoDto vincularTarefa(@PathVariable Long id, @RequestBody TarefaVinculo r) {
        var p = encontrar(id);
        if (r.tarefaId() == null) throw invalido("Informe a tarefa.");
        p.setTarefa(tarefas.findById(r.tarefaId()).orElseThrow(() -> naoEncontrado("Tarefa não encontrada.")));
        p.setLida(true);
        return IntimacaoDto.de(p);
    }

    @PostMapping("/intimacoes/lidas")
    @Transactional
    public Map<String, Integer> marcarTodas() {
        var lista = publicacoes.findByLidaFalseOrderByDataDesc();
        lista.forEach(p -> p.setLida(true));
        return Map.of("marcadas", lista.size());
    }

    /** Movimentacoes e intimacoes de um processo. */
    @GetMapping("/processos/{id:\\d+}")
    @Transactional(readOnly = true)
    public Map<String, Object> doProcesso(@PathVariable Long id) {
        var p = vinculos.processo(id);
        return Map.of(
                "movimentacoes", movimentacoes.findByProcessoIdOrderByDataHoraDescIdDesc(p.getId()).stream().map(MovimentacaoDto::de).toList(),
                "intimacoes", publicacoes.findByProcessoIdOrderByDataDesc(p.getId()).stream().map(IntimacaoDto::de).toList(),
                "consultavel", p.isJudicial() && Datajud.tribunal(br.com.projetoadv.auth.Documentos.digitos(p.getNumero())) != null);
    }

    @PostMapping("/processos/{id:\\d+}/atualizar")
    public Map<String, Integer> atualizarProcesso(@PathVariable Long id) {
        var p = vinculos.processo(id);
        if (!p.isJudicial()) throw invalido("Só processos judiciais são consultados no DataJud.");
        if (Datajud.tribunal(br.com.projetoadv.auth.Documentos.digitos(p.getNumero())) == null) {
            throw invalido("O número deste processo não está no padrão CNJ (20 dígitos), então não dá para consultar o DataJud.");
        }
        try {
            return Map.of("novas", tribunais.atualizarProcesso(p));
        } catch (Tribunais.JaAtualizando e) {
            throw conflito("Já existe uma consulta aos tribunais em andamento. Aguarde alguns instantes.");
        } catch (Datajud.ChaveRecusada | Json.Falha e) {
            throw new org.springframework.web.server.ResponseStatusException(org.springframework.http.HttpStatus.BAD_GATEWAY, e.getMessage());
        }
    }

    private Publicacao encontrar(Long id) {
        return publicacoes.findById(id).orElseThrow(() -> naoEncontrado("Intimação não encontrada."));
    }

    @PostMapping("/processos/{id:\\d+}/lidas")
    @Transactional
    public ResponseEntity<Void> marcarLidasDoProcesso(@PathVariable Long id) {
        movimentacoes.marcarLidas(vinculos.processo(id).getId());
        return ResponseEntity.noContent().build();
    }
}

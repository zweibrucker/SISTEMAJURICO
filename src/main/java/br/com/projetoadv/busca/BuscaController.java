package br.com.projetoadv.busca;

import br.com.projetoadv.auth.Documentos;
import br.com.projetoadv.cliente.ClienteController;
import br.com.projetoadv.model.Cliente;
import br.com.projetoadv.model.Processo;
import br.com.projetoadv.model.Tarefa;
import br.com.projetoadv.repository.ClienteRepository;
import br.com.projetoadv.repository.ProcessoRepository;
import br.com.projetoadv.repository.TarefaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Comparator;
import java.util.List;
import java.util.function.Function;

import static br.com.projetoadv.auth.Documentos.normalizar;

/**
 * Busca geral (Ctrl+K): encontra clientes, processos e tarefas a partir de qualquer tela.
 * Ignora acentos e maiusculas; numeros (CPF, CNPJ, telefone, numero do processo) podem vir com ou sem pontuacao.
 */
@RequiredArgsConstructor
@RestController
public class BuscaController {

    static final int POR_GRUPO = 6;

    public record ClienteItem(Long id, String nome, String tipo, String documento) {}
    /** numero = referencia (numero no judicial, titulo nos servicos). */
    public record ProcessoItem(Long id, String numero, String clienteNome, String status, String tipo, String tipoRotulo) {}
    public record TarefaItem(Long id, String titulo, String clienteNome, String status) {}
    public record Resultado(List<ClienteItem> clientes, List<ProcessoItem> processos, List<TarefaItem> tarefas) {}

    private final ClienteRepository clientes;
    private final ProcessoRepository processos;
    private final TarefaRepository tarefas;

    @GetMapping("/api/busca")
    @Transactional(readOnly = true)
    public Resultado buscar(@RequestParam(defaultValue = "") String q) {
        String termo = normalizar(q);
        if (termo.length() < 2) return new Resultado(List.of(), List.of(), List.of());
        String digitos = Documentos.digitos(q);
        String numero = digitos != null && digitos.length() >= 3 ? digitos : null;

        var cs = clientes.findAll().stream()
                .filter(c -> ClienteController.corresponde(c, termo, digitos))
                .sorted(primeiroQuemComeca(termo, Cliente::getNome))
                .limit(POR_GRUPO)
                .map(c -> new ClienteItem(c.getId(), c.getNome(), c.getTipo().name(), c.getDocumento()))
                .toList();

        var ps = processos.findAll().stream()
                .filter(p -> (numero != null && Documentos.digitos(p.getNumero()) != null && Documentos.digitos(p.getNumero()).contains(numero))
                        || normalizar(p.getNumero()).contains(termo)
                        || normalizar(p.getTitulo()).contains(termo)
                        || normalizar(p.getParteContraria()).contains(termo)
                        || normalizar(p.getCliente().getNome()).contains(termo))
                .sorted(Comparator.comparing((Processo p) -> !Processo.EM_ANDAMENTO.contains(p.getStatus()))
                        .thenComparing(Processo::getCriadoEm, Comparator.reverseOrder()))
                .limit(POR_GRUPO)
                .map(p -> new ProcessoItem(p.getId(), p.referencia(), p.getCliente().getNome(), p.getStatus().name(),
                        p.getTipo().name(), p.getTipo().rotulo))
                .toList();

        var ts = tarefas.findAll().stream()
                .filter(t -> normalizar(t.getTitulo()).contains(termo))
                .sorted(Comparator.comparing((Tarefa t) -> t.getStatus() == Tarefa.Status.CONCLUIDA)
                        .thenComparing(primeiroQuemComeca(termo, Tarefa::getTitulo)))
                .limit(POR_GRUPO)
                .map(t -> new TarefaItem(t.getId(), t.getTitulo(), t.getCliente() == null ? null : t.getCliente().getNome(), t.getStatus().name()))
                .toList();

        return new Resultado(cs, ps, ts);
    }

    /** Ordena quem comeca com o termo antes, depois em ordem alfabetica. */
    private static <T> Comparator<T> primeiroQuemComeca(String termo, Function<T, String> texto) {
        return Comparator.comparing((T x) -> !normalizar(texto.apply(x)).startsWith(termo))
                .thenComparing(x -> normalizar(texto.apply(x)));
    }
}

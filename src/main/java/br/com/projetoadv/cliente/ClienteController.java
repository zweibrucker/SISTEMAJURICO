package br.com.projetoadv.cliente;

import br.com.projetoadv.agenda.AtividadeDto;
import br.com.projetoadv.auth.Documentos;
import br.com.projetoadv.model.Cliente;
import br.com.projetoadv.model.Processo;
import br.com.projetoadv.model.Tarefa;
import br.com.projetoadv.repository.*;
import com.fasterxml.jackson.annotation.JsonUnwrapped;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.text.Normalizer;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/** Clientes: lista, ficha completa, cadastro/edicao, busca (autocomplete) e cadastro rapido. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/clientes")
public class ClienteController {

    public record ClienteResumo(Long id, String nome, String tipo, String documento, String telefone) {
        static ClienteResumo de(Cliente c) {
            return new ClienteResumo(c.getId(), c.getNome(), c.getTipo().name(), c.getDocumento(),
                    c.getTelefone() != null ? c.getTelefone() : c.getCelular());
        }
    }

    /** Linha da lista de clientes. */
    public record ClienteLinha(Long id, String nome, String tipo, String documento, String telefone, String email,
                               String cidade, String uf, long processosAtivos, boolean incompleto, LocalDateTime criadoEm) {}

    public record CadastroRapido(@NotBlank(message = "Informe o nome do cliente") @Size(max = 200) String nome) {}

    public record ClienteRequest(
            @NotBlank(message = "Informe o nome do cliente") @Size(max = 200) String nome,
            @NotNull(message = "Informe se é pessoa física ou jurídica") Cliente.Tipo tipo,
            String documento,
            @Size(max = 30) String rg, @Size(max = 30) String rgOrgao, LocalDate dataNascimento,
            @Size(max = 60) String nacionalidade, @Size(max = 30) String estadoCivil,
            @Size(max = 100) String profissao, @Size(max = 200) String nomeMae,
            @Size(max = 200) String nomeFantasia, @Size(max = 30) String inscricaoEstadual,
            @Size(max = 200) String representanteLegal,
            @Email(message = "E-mail inválido") @Size(max = 200) String email,
            String telefone, String celular,
            String cep, @Size(max = 200) String logradouro, @Size(max = 20) String numero,
            @Size(max = 100) String complemento, @Size(max = 100) String bairro,
            @Size(max = 100) String cidade, String uf,
            @Size(max = 100) String banco, @Size(max = 20) String agencia, @Size(max = 30) String conta,
            @Size(max = 20) String tipoConta, @Size(max = 200) String pix,
            @Size(max = 4000) String observacoes) {}

    /** Ficha completa + numeros para a visao geral. */
    public record ClienteDto(
            @JsonUnwrapped Cliente cliente,
            long processosAtivos, long processosTotal, long tarefasAbertas, long atendimentos, long anexos,
            long atividadesFuturas, List<AtividadeDto> proximasAtividades) {}

    private static final int LIMITE_BUSCA = 10;

    private final ClienteRepository clientes;
    private final ProcessoRepository processos;
    private final TarefaRepository tarefas;
    private final AtendimentoRepository atendimentos;
    private final AnexoRepository anexos;
    private final EventoRepository eventos;
    private final Vinculos vinculos;

    /** Lista completa (filtro por nome, documento, e-mail ou telefone). */
    @GetMapping
    @Transactional(readOnly = true)
    public List<ClienteLinha> listar(@RequestParam(defaultValue = "") String q) {
        String termo = normalizar(q);
        String termoDigitos = Documentos.digitos(q);
        Map<Long, Long> ativos = processos.findAll().stream()
                .filter(p -> p.getStatus() == Processo.Status.ATIVO)
                .collect(Collectors.groupingBy(p -> p.getCliente().getId(), Collectors.counting()));
        return clientes.findAll().stream()
                .filter(c -> termo.isEmpty() || corresponde(c, termo, termoDigitos))
                .sorted(Comparator.comparing((Cliente c) -> normalizar(c.getNome())))
                .map(c -> new ClienteLinha(c.getId(), c.getNome(), c.getTipo().name(), c.getDocumento(),
                        c.getCelular() != null ? c.getCelular() : c.getTelefone(), c.getEmail(),
                        c.getCidade(), c.getUf(), ativos.getOrDefault(c.getId(), 0L), c.isIncompleto(), c.getCriadoEm()))
                .toList();
    }

    @GetMapping("/{id}")
    @Transactional(readOnly = true)
    public ClienteDto ficha(@PathVariable Long id) {
        return dto(vinculos.cliente(id));
    }

    @PostMapping
    @Transactional
    public ClienteDto criar(@Valid @RequestBody ClienteRequest req) {
        var c = new Cliente(req.nome(), req.tipo(), null, null, null);
        aplicar(c, req);
        return dto(clientes.save(c));
    }

    @PutMapping("/{id}")
    @Transactional
    public ClienteDto atualizar(@PathVariable Long id, @Valid @RequestBody ClienteRequest req) {
        var c = vinculos.cliente(id);
        aplicar(c, req);
        return dto(c);
    }

    /** Somente gestores (regra no SecurityConfig). Bloqueia se houver qualquer registro vinculado. */
    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        var c = vinculos.cliente(id);
        try {
            clientes.delete(c);
            clientes.flush();
        } catch (DataIntegrityViolationException e) {
            throw conflito("Este cliente possui registros vinculados "
                    + "(processos, atendimentos, arquivos, tarefas, cálculos, financeiro ou agenda). "
                    + "Remova-os antes de excluir o cliente.");
        }
        return ResponseEntity.noContent().build();
    }

    /**
     * Busca por nome, sem diferenciar maiusculas nem acentos ("joao" encontra "Joao"/"João").
     * Nomes que comecam com o termo aparecem primeiro.
     */
    @GetMapping("/busca")
    @Transactional(readOnly = true)
    public List<ClienteResumo> buscar(@RequestParam(defaultValue = "") String q) {
        String termo = normalizar(q);
        return clientes.findAll().stream()
                .filter(c -> termo.isEmpty() || normalizar(c.getNome()).contains(termo))
                .sorted(Comparator
                        .comparing((Cliente c) -> !normalizar(c.getNome()).startsWith(termo))
                        .thenComparing(c -> normalizar(c.getNome())))
                .limit(LIMITE_BUSCA)
                .map(ClienteResumo::de)
                .toList();
    }

    /** Cria um cliente so com o nome (pessoa fisica). Os demais dados sao completados depois. */
    @PostMapping("/rapido")
    @Transactional
    public ClienteResumo cadastrarRapido(@Valid @RequestBody CadastroRapido req) {
        var c = new Cliente(limparNome(req.nome()), Cliente.Tipo.PF, null, null, null);
        return ClienteResumo.de(clientes.save(c));
    }

    // ------------------------------------------------------------------

    private ClienteDto dto(Cliente c) {
        var procs = processos.findByClienteIdOrderByCriadoEmDesc(c.getId());
        long ativos = procs.stream().filter(p -> p.getStatus() == Processo.Status.ATIVO).count();
        var abertas = eventos.proximasDoCliente(c.getId(), LocalDate.now().atTime(LocalTime.MIN)).stream()
                .filter(e -> !e.isConcluido()).toList();
        var proximas = abertas.stream().limit(5).map(AtividadeDto::de).toList();
        return new ClienteDto(c, ativos, procs.size(),
                tarefas.countByClienteIdAndStatusNot(c.getId(), Tarefa.Status.CONCLUIDA),
                atendimentos.countByClienteId(c.getId()), anexos.countByClienteId(c.getId()),
                abertas.size(), proximas);
    }

    private void aplicar(Cliente c, ClienteRequest r) {
        boolean pf = r.tipo() == Cliente.Tipo.PF;

        String doc = Documentos.digitos(r.documento());
        if (doc != null) {
            if (pf && !Documentos.cpfValido(doc)) throw invalido("CPF inválido.");
            if (!pf && !Documentos.cnpjValido(doc)) throw invalido("CNPJ inválido.");
            boolean duplicado = c.getId() == null ? clientes.existsByDocumento(doc)
                    : clientes.existsByDocumentoAndIdNot(doc, c.getId());
            if (duplicado) throw invalido((pf ? "CPF" : "CNPJ") + " já cadastrado para outro cliente.");
        }
        String tel = Documentos.digitos(r.telefone());
        String cel = Documentos.digitos(r.celular());
        if (tel != null && !Documentos.telefoneValido(tel)) throw invalido("Telefone inválido: informe DDD + número.");
        if (cel != null && !Documentos.telefoneValido(cel)) throw invalido("Celular inválido: informe DDD + número.");
        String cep = Documentos.digitos(r.cep());
        if (cep != null && cep.length() != 8) throw invalido("CEP inválido: deve ter 8 dígitos.");
        String uf = texto(r.uf()) == null ? null : r.uf().trim().toUpperCase();
        if (uf != null && !Documentos.UFS.contains(uf)) throw invalido("UF inválida.");
        if (r.dataNascimento() != null && r.dataNascimento().isAfter(LocalDate.now())) throw invalido("Data de nascimento no futuro.");

        c.setNome(limparNome(r.nome()));
        c.setTipo(r.tipo());
        c.setDocumento(doc);
        // Campos exclusivos de cada tipo sao limpos ao trocar PF <-> PJ
        c.setRg(pf ? texto(r.rg()) : null);
        c.setRgOrgao(pf ? texto(r.rgOrgao()) : null);
        c.setDataNascimento(pf ? r.dataNascimento() : null);
        c.setNacionalidade(pf ? texto(r.nacionalidade()) : null);
        c.setEstadoCivil(pf ? texto(r.estadoCivil()) : null);
        c.setProfissao(pf ? texto(r.profissao()) : null);
        c.setNomeMae(pf ? texto(r.nomeMae()) : null);
        c.setNomeFantasia(pf ? null : texto(r.nomeFantasia()));
        c.setInscricaoEstadual(pf ? null : texto(r.inscricaoEstadual()));
        c.setRepresentanteLegal(pf ? null : texto(r.representanteLegal()));
        c.setEmail(texto(r.email()) == null ? null : r.email().trim().toLowerCase());
        c.setTelefone(tel);
        c.setCelular(cel);
        c.setCep(cep);
        c.setLogradouro(texto(r.logradouro()));
        c.setNumero(texto(r.numero()));
        c.setComplemento(texto(r.complemento()));
        c.setBairro(texto(r.bairro()));
        c.setCidade(texto(r.cidade()));
        c.setUf(uf);
        c.setBanco(texto(r.banco()));
        c.setAgencia(texto(r.agencia()));
        c.setConta(texto(r.conta()));
        c.setTipoConta(texto(r.tipoConta()));
        c.setPix(texto(r.pix()));
        c.setObservacoes(texto(r.observacoes()));
    }

    private static boolean corresponde(Cliente c, String termo, String termoDigitos) {
        if (normalizar(c.getNome()).contains(termo)) return true;
        if (c.getNomeFantasia() != null && normalizar(c.getNomeFantasia()).contains(termo)) return true;
        if (c.getEmail() != null && c.getEmail().contains(termo)) return true;
        if (termoDigitos != null && termoDigitos.length() >= 3) {
            for (String d : new String[]{c.getDocumento(), c.getTelefone(), c.getCelular()}) {
                if (d != null && d.contains(termoDigitos)) return true;
            }
        }
        return false;
    }

    private static String limparNome(String nome) {
        return nome.trim().replaceAll("\\s+", " ");
    }

    /** Minusculas e sem acentos, para comparar nomes. */
    static String normalizar(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .trim();
    }
}

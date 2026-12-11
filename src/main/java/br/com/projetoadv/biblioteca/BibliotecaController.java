package br.com.projetoadv.biblioteca;

import br.com.projetoadv.arquivo.Armazenamento;
import br.com.projetoadv.cliente.Vinculos;
import br.com.projetoadv.model.Anexo;
import br.com.projetoadv.model.Documento;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.AnexoRepository;
import br.com.projetoadv.repository.DocumentoRepository;
import br.com.projetoadv.repository.LancamentoRepository;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/**
 * Biblioteca do escritorio: papel timbrado, contratos, peticoes, declaracoes...
 * Arquivos .docx com campos {{...}} sao preenchidos com os dados do cliente/processo ao gerar.
 */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/biblioteca")
public class BibliotecaController {

    public record DocumentoDto(Long id, String nome, Documento.Categoria categoria, String descricao, String nomeOriginal,
                               long tamanho, boolean docx, boolean visualizavel, String enviadoPorNome,
                               LocalDateTime atualizadoEm, boolean podeExcluir, int versao, LocalDateTime versaoAnteriorEm) {
        static DocumentoDto de(Documento d, Usuario eu) {
            var autor = d.getEnviadoPor();
            boolean dono = autor != null && autor.getId().equals(eu.getId());
            return new DocumentoDto(d.getId(), d.getNome(), d.getCategoria(), d.getDescricao(), d.getNomeOriginal(),
                    d.getTamanho(), d.isDocx(), Armazenamento.visualizavel(d.getTipoConteudo()),
                    autor == null ? null : autor.getNome(), d.getAtualizadoEm(), dono || eu.isGestor(),
                    d.getVersao(), d.getAnteriorNomeArmazenado() == null ? null : d.getAnteriorEm());
        }
    }

    public record DadosRequest(@NotBlank(message = "Informe o nome") @Size(max = 200) String nome,
                               @NotNull(message = "Informe a categoria") Documento.Categoria categoria,
                               @Size(max = 1000) String descricao) {}

    /** Campos encontrados no .docx: automaticos (o sistema preenche) e extras (a pessoa digita ao gerar). */
    public record CamposDoDocumento(List<String> automaticos, List<String> extras) {}

    /** @param salvarNoCliente guarda uma copia nos Arquivos do cliente */
    /** @param lancamentoId recibo: preenche os campos {{recibo_...}} com este lancamento do financeiro do cliente */
    public record GerarRequest(Long clienteId, Long processoId, @Size(max = 100) String cidade,
                               Map<String, String> extras, Boolean salvarNoCliente, Long lancamentoId) {}

    private final DocumentoRepository documentos;
    private final AnexoRepository anexos;
    private final LancamentoRepository lancamentos;
    private final Armazenamento armazenamento;
    private final Vinculos vinculos;

    @GetMapping
    @Transactional(readOnly = true)
    public List<DocumentoDto> listar(Usuario eu) {
        return documentos.findAllByOrderByCategoriaAscNomeAsc().stream().map(d -> DocumentoDto.de(d, eu)).toList();
    }

    @PostMapping
    @Transactional
    public DocumentoDto enviar(@RequestParam("arquivo") MultipartFile arquivo, @RequestParam(required = false) String nome,
                               @RequestParam Documento.Categoria categoria, @RequestParam(required = false) String descricao,
                               Usuario eu) {
        var d = new Documento(null, categoria, eu);
        receberArquivo(d, arquivo);
        d.setNome(limitar(texto(nome) != null ? texto(nome) : semExtensao(d.getNomeOriginal()), 200));
        d.setDescricao(limitar(texto(descricao), 1000));
        return DocumentoDto.de(documentos.save(d), eu);
    }

    @PutMapping("/{id}")
    @Transactional
    public DocumentoDto editar(@PathVariable Long id, @Valid @RequestBody DadosRequest req, Usuario eu) {
        var d = encontrar(id);
        d.setNome(req.nome().trim());
        d.setCategoria(req.categoria());
        d.setDescricao(texto(req.descricao()));
        return DocumentoDto.de(d, eu);
    }

    /** Nova versao do arquivo (ex.: modelo revisado no Word). */
    @PostMapping("/{id}/arquivo")
    @Transactional
    public DocumentoDto substituir(@PathVariable Long id, @RequestParam("arquivo") MultipartFile arquivo, Usuario eu) {
        var d = encontrar(id);
        var r = armazenamento.salvar(arquivo);
        try {
            if (r.nomeOriginal().toLowerCase().endsWith(".docx")) Docx.campos(armazenamento.ler(r.nomeArmazenado()));
        } catch (RuntimeException e) {
            armazenamento.apagar(r.nomeArmazenado()); // arquivo que nao abre nao entra
            throw e;
        }
        // O arquivo atual vira a "versao anterior"; a anterior a ela deixa de ser guardada
        String descartar = d.novaVersao(r.nomeOriginal(), r.nomeArmazenado(), r.tipoConteudo(), r.tamanho());
        if (descartar != null) armazenamento.apagar(descartar);
        return DocumentoDto.de(d, eu);
    }

    /** Volta para a versao anterior do arquivo (a atual vira a anterior, entao da para desfazer). */
    @PostMapping("/{id}/versao-anterior")
    @Transactional
    public DocumentoDto voltarVersao(@PathVariable Long id, Usuario eu) {
        var d = encontrar(id);
        if (d.getAnteriorNomeArmazenado() == null) throw invalido("Este documento não tem versão anterior guardada.");
        d.trocarComAnterior();
        return DocumentoDto.de(d, eu);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long id, Usuario eu) {
        var d = encontrar(id);
        if (!DocumentoDto.de(d, eu).podeExcluir()) throw proibido("Só quem enviou o documento ou um gestor pode excluí-lo.");
        documentos.delete(d);
        armazenamento.apagar(d.getNomeArmazenado());
        if (d.getAnteriorNomeArmazenado() != null) armazenamento.apagar(d.getAnteriorNomeArmazenado());
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/{id}/arquivo")
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> baixar(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean baixar) {
        var d = encontrar(id);
        return armazenamento.resposta(d.getNomeArmazenado(), d.getNomeOriginal(), d.getTipoConteudo(), d.getTamanho(), baixar);
    }

    /** Lista de campos automaticos, para quem monta modelos no Word. */
    @GetMapping("/campos")
    public List<CamposDocumento.Campo> camposDisponiveis() {
        return CamposDocumento.TODOS;
    }

    @GetMapping("/{id}/campos")
    @Transactional(readOnly = true)
    public CamposDoDocumento camposDoDocumento(@PathVariable Long id) {
        var achados = Docx.campos(armazenamento.ler(encontrarDocx(id).getNomeArmazenado()));
        return new CamposDoDocumento(
                achados.stream().filter(CamposDocumento.CHAVES::contains).toList(),
                achados.stream().filter(c -> !CamposDocumento.CHAVES.contains(c)).toList());
    }

    /** Preenche os {{campos}} e devolve o .docx para baixar; se pedido, guarda uma copia nos arquivos do cliente. */
    @PostMapping("/{id}/gerar")
    @Transactional
    public ResponseEntity<byte[]> gerar(@PathVariable Long id, @Valid @RequestBody GerarRequest req, Usuario eu) {
        var modelo = encontrarDocx(id);
        var processo = req.processoId() == null ? null : vinculos.processo(req.processoId());
        var cliente = req.clienteId() != null ? vinculos.cliente(req.clienteId()) : (processo == null ? null : processo.getCliente());
        if (processo != null) vinculos.processoDoCliente(processo.getId(), cliente);

        var valores = new HashMap<>(CamposDocumento.valores(cliente, processo, eu, texto(req.cidade())));
        if (req.lancamentoId() != null) {
            var l = lancamentos.findById(req.lancamentoId())
                    .filter(x -> cliente != null && x.getCliente().getId().equals(cliente.getId()))
                    .orElseThrow(() -> naoEncontrado("Lançamento não encontrado neste cliente."));
            valores.putAll(CamposDocumento.recibo(l));
        }
        if (req.extras() != null) req.extras().forEach((k, v) -> { if (texto(v) != null) valores.put(Docx.chave(k), v.trim()); });
        byte[] arquivo = Docx.preencher(armazenamento.ler(modelo.getNomeArmazenado()), valores);
        String nomeArquivo = limitar(modelo.getNome() + (cliente != null ? " - " + cliente.getNome() : ""), 180) + ".docx";

        var headers = new HttpHeaders();
        headers.setContentType(MediaType.parseMediaType(Armazenamento.DOCX));
        headers.setContentDisposition(ContentDisposition.attachment().filename(Armazenamento.nomeSeguro(nomeArquivo), StandardCharsets.UTF_8).build());
        if (Boolean.TRUE.equals(req.salvarNoCliente())) {
            if (cliente == null) throw invalido("Selecione o cliente para salvar o documento nos arquivos dele.");
            var r = armazenamento.salvar(nomeArquivo, arquivo, Armazenamento.DOCX);
            var anexo = new Anexo(cliente, r.nomeOriginal(), r.nomeArmazenado(), r.tipoConteudo(), r.tamanho(), eu);
            anexo.setProcesso(processo);
            anexo.setDescricao("Gerado pela biblioteca: " + modelo.getNome());
            anexos.save(anexo);
            headers.add("X-Salvo-No-Cliente", "true");
        }
        return ResponseEntity.ok().headers(headers).body(arquivo);
    }

    // ------------------------------------------------------------------ apoio

    /** Grava o arquivo enviado no documento; um .docx que nao abre e recusado (e apagado do disco). */
    private void receberArquivo(Documento d, MultipartFile arquivo) {
        var r = armazenamento.salvar(arquivo);
        d.definirArquivo(r.nomeOriginal(), r.nomeArmazenado(), r.tipoConteudo(), r.tamanho());
        try {
            if (d.isDocx()) Docx.campos(armazenamento.ler(r.nomeArmazenado()));
        } catch (RuntimeException e) {
            armazenamento.apagar(r.nomeArmazenado());
            throw e;
        }
    }

    private Documento encontrar(Long id) {
        return documentos.findById(id).orElseThrow(() -> naoEncontrado("Documento não encontrado."));
    }

    private Documento encontrarDocx(Long id) {
        var d = encontrar(id);
        if (!d.isDocx()) throw invalido("Só documentos do Word (.docx) podem ser preenchidos automaticamente.");
        return d;
    }

    private static String semExtensao(String nome) {
        int p = nome.lastIndexOf('.');
        return p > 0 ? nome.substring(0, p) : nome;
    }

    private static String limitar(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}

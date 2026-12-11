package br.com.projetoadv.cliente;

import br.com.projetoadv.arquivo.Armazenamento;
import br.com.projetoadv.model.Anexo;
import br.com.projetoadv.model.Usuario;
import br.com.projetoadv.repository.AnexoRepository;
import org.springframework.core.io.Resource;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;

import static br.com.projetoadv.cliente.Vinculos.texto;
import static br.com.projetoadv.config.Erro.*;

/** Arquivos do cliente. O conteudo fica em disco (ver Armazenamento); o banco guarda so os metadados. */
@RequiredArgsConstructor
@RestController
@RequestMapping("/api/clientes/{clienteId}/anexos")
public class AnexoController {

    public record AnexoDto(Long id, String nome, String tipoConteudo, long tamanho, String descricao,
                           Long processoId, String processoNumero, String enviadoPorNome, LocalDateTime enviadoEm,
                           boolean visualizavel) {
        static AnexoDto de(Anexo a) {
            var p = a.getProcesso();
            var u = a.getEnviadoPor();
            return new AnexoDto(a.getId(), a.getNomeOriginal(), a.getTipoConteudo(), a.getTamanho(), a.getDescricao(),
                    p == null ? null : p.getId(), p == null ? null : p.referenciaComTipo(),
                    u == null ? null : u.getNome(), a.getEnviadoEm(), Armazenamento.visualizavel(a.getTipoConteudo()));
        }
    }

    private final AnexoRepository anexos;
    private final Vinculos vinculos;
    private final Armazenamento armazenamento;

    @GetMapping
    @Transactional(readOnly = true)
    public List<AnexoDto> listar(@PathVariable Long clienteId) {
        vinculos.cliente(clienteId);
        return anexos.findByClienteIdOrderByEnviadoEmDesc(clienteId).stream().map(AnexoDto::de).toList();
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public AnexoDto enviar(@PathVariable Long clienteId,
                           @RequestParam("arquivo") MultipartFile arquivo,
                           @RequestParam(required = false) String descricao,
                           @RequestParam(required = false) Long processoId,
                           Usuario eu) {
        var cliente = vinculos.cliente(clienteId);
        var processo = vinculos.processoDoCliente(processoId, cliente);
        var r = armazenamento.salvar(arquivo);
        try {
            var a = new Anexo(cliente, r.nomeOriginal(), r.nomeArmazenado(), r.tipoConteudo(), r.tamanho(), eu);
            a.setProcesso(processo);
            String d = texto(descricao);
            a.setDescricao(d == null ? null : d.substring(0, Math.min(d.length(), 250)));
            return AnexoDto.de(anexos.saveAndFlush(a));
        } catch (RuntimeException e) {
            armazenamento.apagar(r.nomeArmazenado()); // sem registro no banco, o arquivo nao deve ficar orfao
            throw e;
        }
    }

    /** Abre (PDF/imagem) ou baixa o arquivo. ?baixar=true forca o download. */
    @GetMapping("/{id}/arquivo")
    @Transactional(readOnly = true)
    public ResponseEntity<Resource> arquivo(@PathVariable Long clienteId, @PathVariable Long id,
                                            @RequestParam(defaultValue = "false") boolean baixar) {
        var a = encontrar(clienteId, id);
        return armazenamento.resposta(a.getNomeArmazenado(), a.getNomeOriginal(), a.getTipoConteudo(), a.getTamanho(), baixar);
    }

    @DeleteMapping("/{id}")
    @Transactional
    public ResponseEntity<Void> excluir(@PathVariable Long clienteId, @PathVariable Long id) {
        var a = encontrar(clienteId, id);
        anexos.delete(a);
        anexos.flush();
        armazenamento.apagar(a.getNomeArmazenado());
        return ResponseEntity.noContent().build();
    }

    private Anexo encontrar(Long clienteId, Long id) {
        return anexos.findById(id)
                .filter(a -> a.getCliente().getId().equals(clienteId))
                .orElseThrow(() -> naoEncontrado("Arquivo não encontrado."));
    }
}

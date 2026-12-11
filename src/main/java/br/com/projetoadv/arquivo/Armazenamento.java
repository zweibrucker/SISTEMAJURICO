package br.com.projetoadv.arquivo;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.FileSystemResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDateTime;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

import static br.com.projetoadv.config.Erro.*;

/**
 * Guarda arquivos enviados em disco (app.arquivos.dir) ou, na hospedagem sem disco, no banco
 * (jura.arquivos.no-banco=true, tabela arquivo_conteudo), com nome UUID, e os devolve com cabecalhos seguros.
 * Apenas PDF e imagens abrem no navegador; o resto e sempre baixado.
 */
@Component
public class Armazenamento {

    /** Tipos seguros para abrir direto no navegador (nada de HTML/SVG, que poderiam executar scripts). */
    private static final Set<String> VISUALIZAVEIS = Set.of(
            "application/pdf", "image/png", "image/jpeg", "image/gif", "image/webp");

    public static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    /** Dados de um arquivo recebido. */
    public record Recebido(String nomeOriginal, String nomeArmazenado, String tipoConteudo, long tamanho) {}

    private final Path pasta;
    /** Com jura.arquivos.no-banco=true (hospedagem sem disco), o conteudo fica na tabela arquivo_conteudo. */
    private final JdbcTemplate banco;

    public Armazenamento(@Value("${app.arquivos.dir:./data/arquivos}") String pasta,
                         @Value("${jura.arquivos.no-banco:false}") boolean noBanco,
                         JdbcTemplate jdbc) throws IOException {
        this.banco = noBanco ? jdbc : null;
        this.pasta = Path.of(pasta).toAbsolutePath().normalize();
        if (!noBanco) Files.createDirectories(this.pasta);
    }

    public Recebido salvar(MultipartFile arquivo) {
        if (arquivo == null || arquivo.isEmpty()) {
            throw invalido("Selecione um arquivo.");
        }
        String nome = nomeSeguro(arquivo.getOriginalFilename());
        String armazenado = UUID.randomUUID().toString();
        try {
            if (banco != null) {
                gravarNoBanco(armazenado, arquivo.getBytes());
            } else {
                try (var in = arquivo.getInputStream()) {
                    Files.copy(in, pasta.resolve(armazenado), StandardCopyOption.REPLACE_EXISTING);
                }
            }
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível salvar o arquivo.");
        }
        return new Recebido(nome, armazenado, tipoConteudo(arquivo.getContentType(), nome), arquivo.getSize());
    }

    /** Guarda um arquivo gerado pelo proprio sistema (ex.: documento preenchido). */
    public Recebido salvar(String nomeOriginal, byte[] conteudo, String tipo) {
        String nome = nomeSeguro(nomeOriginal);
        String armazenado = UUID.randomUUID().toString();
        try {
            if (banco != null) gravarNoBanco(armazenado, conteudo);
            else Files.write(pasta.resolve(armazenado), conteudo);
        } catch (IOException e) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "Não foi possível salvar o arquivo.");
        }
        return new Recebido(nome, armazenado, tipo, conteudo.length);
    }

    /** Grava (ou substitui) o conteudo na tabela arquivo_conteudo. Usado tambem para levar a pasta ao banco. */
    public void gravarNoBanco(String armazenado, byte[] conteudo) {
        banco.update("delete from arquivo_conteudo where nome_armazenado = ?", armazenado);
        banco.update("insert into arquivo_conteudo (nome_armazenado, conteudo, tamanho, criado_em) values (?, ?, ?, ?)",
                armazenado, conteudo, conteudo.length, LocalDateTime.now());
    }

    public boolean noBanco() {
        return banco != null;
    }

    /** Conteudo de um arquivo guardado (ex.: modelo .docx a ser preenchido). */
    public byte[] ler(String armazenado) {
        if (banco != null) {
            var achados = banco.query("select conteudo from arquivo_conteudo where nome_armazenado = ?",
                    (r, i) -> r.getBytes(1), armazenado);
            if (achados.isEmpty()) throw naoEncontrado("Arquivo não encontrado no servidor.");
            return achados.get(0);
        }
        try {
            return Files.readAllBytes(pasta.resolve(armazenado));
        } catch (IOException e) {
            throw naoEncontrado("Arquivo não encontrado no servidor.");
        }
    }

    /** Apaga o conteudo (ignora se ja nao existir). */
    public void apagar(String armazenado) {
        if (banco != null) {
            banco.update("delete from arquivo_conteudo where nome_armazenado = ?", armazenado);
            return;
        }
        try {
            Files.deleteIfExists(pasta.resolve(armazenado));
        } catch (IOException e) {
            // arquivo preso por outro programa: fica orfao, mas o registro ja foi removido
        }
    }

    public ResponseEntity<Resource> resposta(String armazenado, String nomeOriginal, String tipo, long tamanho, boolean baixar) {
        Resource corpo;
        if (banco != null) {
            corpo = new ByteArrayResource(ler(armazenado));
        } else {
            Path caminho = pasta.resolve(armazenado);
            if (!Files.isRegularFile(caminho)) {
                throw naoEncontrado("Arquivo não encontrado no servidor.");
            }
            corpo = new FileSystemResource(caminho);
        }
        boolean inline = !baixar && visualizavel(tipo);
        var disposicao = (inline ? ContentDisposition.inline() : ContentDisposition.attachment())
                .filename(nomeOriginal, StandardCharsets.UTF_8).build();
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, disposicao.toString())
                .contentType(inline ? MediaType.parseMediaType(tipo) : MediaType.APPLICATION_OCTET_STREAM)
                .contentLength(tamanho)
                .body(corpo);
    }

    public static boolean visualizavel(String tipo) {
        return tipo != null && VISUALIZAVEIS.contains(tipo);
    }

    /** So o nome (sem pastas), sem caracteres de controle, ate 200 caracteres. */
    public static String nomeSeguro(String original) {
        String nome = original == null ? "" : original.replace('\\', '/');
        nome = nome.substring(nome.lastIndexOf('/') + 1).replaceAll("[\\p{Cntrl}\"]", "").trim();
        if (nome.isEmpty()) nome = "arquivo";
        if (nome.length() > 200) {
            int ponto = nome.lastIndexOf('.');
            String ext = ponto > 0 && nome.length() - ponto <= 10 ? nome.substring(ponto) : "";
            nome = nome.substring(0, 200 - ext.length()) + ext;
        }
        return nome;
    }

    /** Tipo informado pelo navegador; se vier generico, deduz pela extensao. */
    static String tipoConteudo(String informado, String nome) {
        String t = informado == null ? "" : informado.toLowerCase(Locale.ROOT).split(";")[0].trim();
        if (!t.isEmpty() && !t.equals("application/octet-stream")) return t;
        String n = nome.toLowerCase(Locale.ROOT);
        if (n.endsWith(".pdf")) return "application/pdf";
        if (n.endsWith(".png")) return "image/png";
        if (n.endsWith(".jpg") || n.endsWith(".jpeg")) return "image/jpeg";
        if (n.endsWith(".docx")) return DOCX;
        return "application/octet-stream";
    }
}

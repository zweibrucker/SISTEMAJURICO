package br.com.projetoadv.biblioteca;

import br.com.projetoadv.TesteApi;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Biblioteca: envia um modelo .docx com {{campos}} e gera o documento preenchido com os dados do cliente. */
class BibliotecaApiTest extends TesteApi {

    private static final String DOCX = "application/vnd.openxmlformats-officedocument.wordprocessingml.document";

    /** .docx minimo com um paragrafo de texto. */
    static byte[] docx(String texto) throws Exception {
        var saida = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(saida)) {
            zip.putNextEntry(new ZipEntry("[Content_Types].xml"));
            zip.write("""
                    <?xml version="1.0" encoding="UTF-8"?><Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="xml" ContentType="application/xml"/><Override PartName="/word/document.xml"
                    ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/></Types>""".getBytes(StandardCharsets.UTF_8));
            zip.putNextEntry(new ZipEntry("word/document.xml"));
            zip.write(("<?xml version=\"1.0\" encoding=\"UTF-8\"?><w:document xmlns:w=\"http://schemas.openxmlformats.org/wordprocessingml/2006/main\">"
                    + "<w:body><w:p><w:r><w:t>" + texto + "</w:t></w:r></w:p></w:body></w:document>").getBytes(StandardCharsets.UTF_8));
        }
        return saida.toByteArray();
    }

    static String documentoXml(byte[] docx) throws Exception {
        try (var zip = new ZipInputStream(new ByteArrayInputStream(docx))) {
            for (var e = zip.getNextEntry(); e != null; e = zip.getNextEntry()) {
                if (e.getName().equals("word/document.xml")) return new String(zip.readAllBytes(), StandardCharsets.UTF_8);
            }
        }
        return null;
    }

    @Test
    void enviaModeloEGeraPreenchido() throws Exception {
        long cliente = novoCliente("Helena Prado");
        var arquivo = new MockMultipartFile("arquivo", "Procuração.docx", DOCX, docx("Outorgante: {{cliente_nome}}, {{cidade}}."));
        long modelo = id(como(GESTORA, MockMvcRequestBuilders.multipart("/api/biblioteca").file(arquivo).param("categoria", "PROCURACAO"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.nome").value("Procuração")), "$.id");

        como(COLABORADORA, get("/api/biblioteca/" + modelo + "/campos")).andExpect(status().isOk());

        byte[] gerado = como(COLABORADORA, post("/api/biblioteca/" + modelo + "/gerar", "{\"clienteId\":" + cliente + ",\"cidade\":\"Campinas\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", containsString("Helena Prado")))
                .andReturn().getResponse().getContentAsByteArray();
        String xml = documentoXml(gerado);
        assertTrue(xml.contains("Outorgante: Helena Prado, Campinas."), xml);
    }

    @Test
    void salvarNoClienteExigeCliente() throws Exception {
        var arquivo = new MockMultipartFile("arquivo", "Recibo.docx", DOCX, docx("Recibo {{cliente_nome}}"));
        long modelo = id(como(GESTORA, MockMvcRequestBuilders.multipart("/api/biblioteca").file(arquivo).param("categoria", "RECIBO")), "$.id");
        como(GESTORA, post("/api/biblioteca/" + modelo + "/gerar", "{\"salvarNoCliente\":true}")).andExpect(status().isBadRequest());
    }

    @Test
    void soQuemEnviouOuOGestorExclui() throws Exception {
        var arquivo = new MockMultipartFile("arquivo", "Modelo da gestora.docx", DOCX, docx("x"));
        long modelo = id(como(GESTORA, MockMvcRequestBuilders.multipart("/api/biblioteca").file(arquivo).param("categoria", "OUTRO")), "$.id");
        como(COLABORADORA, delete("/api/biblioteca/" + modelo)).andExpect(status().isForbidden());
        como(GESTORA, delete("/api/biblioteca/" + modelo)).andExpect(status().isNoContent());
    }
}

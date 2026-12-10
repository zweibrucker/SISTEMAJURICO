package br.com.projetoadv.biblioteca;

import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.*;
import java.util.function.UnaryOperator;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Campos {{nome_do_campo}} em arquivos Word (.docx): encontrar e preencher, sem bibliotecas externas.
 * Vale para corpo, cabecalho, rodape e notas. O Word costuma quebrar o texto digitado em varios
 * trechos internos (runs); a busca atravessa esses trechos.
 */
public final class Docx {

    private Docx() {}

    /** {{ campo }} mesmo quando o Word separa as chaves ou o nome em varios trechos. */
    private static final Pattern CAMPO = Pattern.compile("\\{(?:<[^>]+>)*\\{((?:<[^>]+>|[^{}<])*?)\\}(?:<[^>]+>)*\\}");
    private static final Pattern TAG = Pattern.compile("<[^>]+>");
    private static final Pattern PARTE_TEXTO = Pattern.compile("word/(document|header\\d*|footer\\d*|footnotes|endnotes)\\.xml");
    private static final String EM_BRANCO = "____________________";

    /** "Cliente Nome" / "cliente_nome" / "CLIENTE-NOME" -> "cliente_nome" */
    public static String chave(String bruto) {
        String s = Normalizer.normalize(bruto.trim(), Normalizer.Form.NFD).replaceAll("\\p{M}", "");
        return s.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "_").replaceAll("^_|_$", "");
    }

    /** Campos encontrados, na ordem em que aparecem. Tambem serve para validar o arquivo. */
    public static List<String> campos(byte[] docx) {
        var achados = new LinkedHashSet<String>();
        percorrer(docx, xml -> {
            Matcher m = CAMPO.matcher(xml);
            while (m.find()) {
                String c = nomeDoCampo(m);
                if (c != null && !c.isEmpty()) achados.add(c);
            }
            return xml;
        });
        return List.copyOf(achados);
    }

    /** Troca cada {{campo}} pelo valor; sem valor vira uma linha "____" para completar a mao. */
    public static byte[] preencher(byte[] docx, Map<String, String> valores) {
        return percorrer(docx, xml -> CAMPO.matcher(xml).replaceAll(m -> {
            String c = nomeDoCampo(m);
            if (c == null) return Matcher.quoteReplacement(m.group());
            String valor = valores.getOrDefault(c, "");
            return Matcher.quoteReplacement(textoXml(valor.isBlank() ? EM_BRANCO : valor));
        }));
    }

    /** Nome normalizado do campo, ou null se o "campo" atravessa paragrafos/celulas (entao e outra coisa). */
    private static String nomeDoCampo(java.util.regex.MatchResult m) {
        String miolo = m.group(1);
        if (miolo.contains("<w:p ") || miolo.contains("<w:p>") || miolo.contains("</w:p>") || miolo.contains("<w:tc")) return null;
        return chave(TAG.matcher(miolo).replaceAll(""));
    }

    /** Escapa para XML; quebras de linha viram quebras do Word dentro do mesmo paragrafo. */
    private static String textoXml(String texto) {
        return texto.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
                .replace("\r\n", "\n").replace("\n", "</w:t><w:br/><w:t xml:space=\"preserve\">");
    }

    /** Le o .docx, aplica a funcao em cada parte de texto e grava um novo .docx (demais partes intactas). */
    private static byte[] percorrer(byte[] docx, UnaryOperator<String> alterar) {
        var saida = new ByteArrayOutputStream();
        boolean temDocumento = false;
        try (var zin = new ZipInputStream(new ByteArrayInputStream(docx)); var zout = new ZipOutputStream(saida)) {
            for (ZipEntry e; (e = zin.getNextEntry()) != null; ) {
                byte[] dados = zin.readAllBytes();
                if (PARTE_TEXTO.matcher(e.getName()).matches()) {
                    temDocumento |= e.getName().equals("word/document.xml");
                    dados = alterar.apply(new String(dados, StandardCharsets.UTF_8)).getBytes(StandardCharsets.UTF_8);
                }
                zout.putNextEntry(new ZipEntry(e.getName()));
                zout.write(dados);
                zout.closeEntry();
            }
        } catch (IOException ex) {
            temDocumento = false;
        }
        if (!temDocumento) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Não foi possível ler o arquivo. Use um documento do Word salvo como .docx.");
        }
        return saida.toByteArray();
    }
}

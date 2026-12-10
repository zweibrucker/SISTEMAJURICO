package br.com.projetoadv.relatorio;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Gera o arquivo Excel (.xlsx) de um relatorio, sem biblioteca externa: o .xlsx e um zip de arquivos XML.
 * Uma aba "Resumo" com os indicadores e uma aba por tabela; dinheiro e datas saem como numero/data de verdade
 * (da para somar e filtrar no Excel).
 */
final class Planilha {

    // Estilos (indice em cellXfs do styles.xml)
    private static final int NORMAL = 0, CABECALHO = 1, MOEDA = 2, DATA = 3, TOTAL_MOEDA = 4, TOTAL = 5, TITULO = 6, PERCENTUAL = 7;
    private static final LocalDate EPOCA_EXCEL = LocalDate.of(1899, 12, 30);

    private Planilha() {}

    static byte[] gerar(Relatorio r) {
        var abas = new ArrayList<String[]>(); // {nome, xml}
        abas.add(new String[]{"Resumo", resumo(r)});
        for (var t : r.tabelas()) abas.add(new String[]{nomeAba(t.titulo(), abas), tabela(r, t)});

        var saida = new ByteArrayOutputStream();
        try (var zip = new ZipOutputStream(saida)) {
            var tipos = new StringBuilder("""
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
                    <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
                    <Default Extension="xml" ContentType="application/xml"/>
                    <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
                    <Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>
                    """);
            var livro = new StringBuilder("""
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"><sheets>""");
            var rels = new StringBuilder("""
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">""");
            for (int i = 1; i <= abas.size(); i++) {
                tipos.append("<Override PartName=\"/xl/worksheets/sheet%d.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml\"/>".formatted(i));
                livro.append("<sheet name=\"%s\" sheetId=\"%d\" r:id=\"rId%d\"/>".formatted(xml(abas.get(i - 1)[0]), i, i));
                rels.append("<Relationship Id=\"rId%d\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet\" Target=\"worksheets/sheet%d.xml\"/>".formatted(i, i));
                arquivo(zip, "xl/worksheets/sheet" + i + ".xml", abas.get(i - 1)[1]);
            }
            rels.append("<Relationship Id=\"rId%d\" Type=\"http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles\" Target=\"styles.xml\"/>".formatted(abas.size() + 1));
            arquivo(zip, "[Content_Types].xml", tipos + "</Types>");
            arquivo(zip, "_rels/.rels", """
                    <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                    <Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
                    <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
                    </Relationships>""");
            arquivo(zip, "xl/workbook.xml", livro + "</sheets></workbook>");
            arquivo(zip, "xl/_rels/workbook.xml.rels", rels + "</Relationships>");
            arquivo(zip, "xl/styles.xml", ESTILOS);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return saida.toByteArray();
    }

    private static String resumo(Relatorio r) {
        var linhas = new ArrayList<String>();
        linhas.add(linha(1, celula("A1", r.titulo(), TITULO)));
        linhas.add(linha(2, celula("A2", r.periodo(), NORMAL)));
        linhas.add(linha(4, celula("A4", "Indicador", CABECALHO) + celula("B4", "Valor", CABECALHO)));
        int n = 5;
        for (var i : r.indicadores()) {
            int estilo = switch (i.tipo()) { case "MOEDA" -> MOEDA; case "PERCENTUAL" -> PERCENTUAL; default -> NORMAL; };
            Object valor = "PERCENTUAL".equals(i.tipo()) && i.valor() instanceof Number p ? p.doubleValue() / 100 : i.valor();
            linhas.add(linha(n, celula("A" + n, i.rotulo(), NORMAL) + celula("B" + n, valor, estilo)));
            n++;
        }
        return folha(new int[]{38, 20}, linhas);
    }

    private static String tabela(Relatorio r, Relatorio.Tabela t) {
        var colunas = t.colunas();
        int[] larguras = new int[colunas.size()];
        for (int c = 0; c < colunas.size(); c++) {
            int minimo = switch (colunas.get(c).tipo()) { case "MOEDA" -> 17; case "DATA" -> 12; default -> 10; };
            larguras[c] = Math.max(minimo, colunas.get(c).nome().length() + 2);
        }

        var linhas = new ArrayList<String>();
        linhas.add(linha(1, celula("A1", t.titulo(), TITULO)));
        linhas.add(linha(2, celula("A2", r.titulo() + " · " + r.periodo(), NORMAL)));
        var cab = new StringBuilder();
        for (int c = 0; c < colunas.size(); c++) cab.append(celula(ref(c, 4), colunas.get(c).nome(), CABECALHO));
        linhas.add(linha(4, cab.toString()));
        int n = 5;
        for (var valores : t.linhas()) {
            linhas.add(linha(n, celulas(colunas, valores, n, false, larguras)));
            n++;
        }
        if (t.total() != null) linhas.add(linha(n, celulas(colunas, t.total(), n, true, larguras)));
        return folha(larguras, linhas);
    }

    private static String celulas(List<Relatorio.Coluna> colunas, List<Object> valores, int n, boolean total, int[] larguras) {
        var sb = new StringBuilder();
        for (int c = 0; c < colunas.size() && c < valores.size(); c++) {
            Object v = valores.get(c);
            int estilo = switch (colunas.get(c).tipo()) {
                case "MOEDA" -> total ? TOTAL_MOEDA : MOEDA;
                case "DATA" -> DATA;
                default -> total ? TOTAL : NORMAL;
            };
            if (v instanceof String s) larguras[c] = Math.min(60, Math.max(larguras[c], s.length() + 2));
            sb.append(celula(ref(c, n), v, estilo));
        }
        return sb.toString();
    }

    private static String celula(String ref, Object v, int estilo) {
        return switch (v) {
            case null -> "<c r=\"%s\" s=\"%d\"/>".formatted(ref, estilo);
            case LocalDate d -> "<c r=\"%s\" s=\"%d\"><v>%d</v></c>".formatted(ref, estilo, ChronoUnit.DAYS.between(EPOCA_EXCEL, d));
            case BigDecimal b -> "<c r=\"%s\" s=\"%d\"><v>%s</v></c>".formatted(ref, estilo, b.toPlainString());
            case Number num -> "<c r=\"%s\" s=\"%d\"><v>%s</v></c>".formatted(ref, estilo, num);
            default -> "<c r=\"%s\" s=\"%d\" t=\"inlineStr\"><is><t xml:space=\"preserve\">%s</t></is></c>".formatted(ref, estilo, xml(v.toString()));
        };
    }

    private static String linha(int n, String celulas) {
        return "<row r=\"" + n + "\">" + celulas + "</row>";
    }

    private static String folha(int[] larguras, List<String> linhas) {
        var cols = new StringBuilder("<cols>");
        for (int c = 0; c < larguras.length; c++) cols.append("<col min=\"%d\" max=\"%d\" width=\"%d\" customWidth=\"1\"/>".formatted(c + 1, c + 1, larguras[c]));
        return """
                <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
                <worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">"""
                + cols + "</cols><sheetData>" + String.join("", linhas) + "</sheetData></worksheet>";
    }

    /** A1, B1... AA1 */
    static String ref(int coluna, int linha) {
        String letras = "";
        for (int c = coluna + 1; c > 0; c = (c - 1) / 26) letras = (char) ('A' + (c - 1) % 26) + letras;
        return letras + linha;
    }

    /** Nome de aba valido (max. 31 caracteres, sem []:*?/\) e sem repetir. */
    private static String nomeAba(String titulo, List<String[]> abas) {
        String base = titulo.replaceAll("[\\[\\]:*?/\\\\]", " ").trim();
        if (base.length() > 28) base = base.substring(0, 28);
        String nome = base;
        for (int i = 2; ; i++) {
            final String candidato = nome;
            if (abas.stream().noneMatch(a -> a[0].equalsIgnoreCase(candidato))) return nome;
            nome = base + " " + i;
        }
    }

    /** Escapa texto para XML e remove caracteres de controle (o Excel recusa o arquivo se houver). */
    static String xml(String s) {
        return s.replaceAll("[\\x00-\\x08\\x0B\\x0C\\x0E-\\x1F]", "")
                .replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static void arquivo(ZipOutputStream zip, String nome, String conteudo) throws IOException {
        zip.putNextEntry(new ZipEntry(nome));
        zip.write(conteudo.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    private static final String ESTILOS = """
            <?xml version="1.0" encoding="UTF-8" standalone="yes"?>
            <styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
            <numFmts count="2"><numFmt numFmtId="164" formatCode="&quot;R$&quot; #,##0.00"/><numFmt numFmtId="165" formatCode="dd/mm/yyyy"/></numFmts>
            <fonts count="3"><font><sz val="11"/><name val="Calibri"/></font><font><b/><sz val="11"/><color rgb="FF0C0636"/><name val="Calibri"/></font><font><b/><sz val="14"/><color rgb="FF0C0636"/><name val="Calibri"/></font></fonts>
            <fills count="3"><fill><patternFill patternType="none"/></fill><fill><patternFill patternType="gray125"/></fill><fill><patternFill patternType="solid"><fgColor rgb="FFECECDD"/></patternFill></fill></fills>
            <borders count="2"><border/><border><bottom style="thin"><color rgb="FFD7BD88"/></bottom></border></borders>
            <cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>
            <cellXfs count="8">
            <xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>
            <xf numFmtId="0" fontId="1" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1"/>
            <xf numFmtId="164" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
            <xf numFmtId="165" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
            <xf numFmtId="164" fontId="1" fillId="2" borderId="0" xfId="0" applyNumberFormat="1" applyFont="1" applyFill="1"/>
            <xf numFmtId="0" fontId="1" fillId="2" borderId="0" xfId="0" applyFont="1" applyFill="1"/>
            <xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1"/>
            <xf numFmtId="10" fontId="0" fillId="0" borderId="0" xfId="0" applyNumberFormat="1"/>
            </cellXfs>
            </styleSheet>""";
}

package br.com.projetoadv.relatorio;

import java.util.List;

/**
 * Relatorio pronto para a tela e para o Excel: indicadores (numeros de destaque) + tabelas.
 * Os valores das linhas sao String, Number (BigDecimal = dinheiro) ou LocalDate.
 */
public record Relatorio(String titulo, String periodo, List<Indicador> indicadores, List<Tabela> tabelas) {

    /** tipo: NUMERO, MOEDA ou PERCENTUAL. destaque: "", "ok", "warn" ou "danger". */
    public record Indicador(String rotulo, Object valor, String tipo, String destaque) {}

    /** tipo: TEXTO, NUMERO, MOEDA ou DATA. */
    public record Coluna(String nome, String tipo) {}

    /** total: linha de totais (ou null). link: endereco da tela para cada linha (ou null), ex.: "#/clientes/5". */
    public record Tabela(String titulo, List<Coluna> colunas, List<List<Object>> linhas, List<Object> total, List<String> links) {}

    static Coluna texto(String nome) { return new Coluna(nome, "TEXTO"); }
    static Coluna numero(String nome) { return new Coluna(nome, "NUMERO"); }
    static Coluna moeda(String nome) { return new Coluna(nome, "MOEDA"); }
    static Coluna data(String nome) { return new Coluna(nome, "DATA"); }
}

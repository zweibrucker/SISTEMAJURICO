package br.com.projetoadv.biblioteca;

import br.com.projetoadv.model.Cliente;
import br.com.projetoadv.model.Lancamento;
import br.com.projetoadv.model.Processo;
import br.com.projetoadv.model.Usuario;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

/**
 * Campos que o sistema preenche sozinho nos documentos ({{cliente_nome}}, {{processo_numero}}...).
 * Os nomes sao em portugues, sem acento, com "_" - assim e facil digitar no Word.
 */
public final class CamposDocumento {

    private CamposDocumento() {}

    public record Campo(String chave, String descricao, String grupo) {}

    public static final List<Campo> TODOS = List.of(
            new Campo("cliente_nome", "Nome completo ou razão social", "Cliente"),
            new Campo("cliente_qualificacao", "Qualificação completa (nacionalidade, estado civil, profissão, documentos e endereço)", "Cliente"),
            new Campo("cliente_documento", "CPF ou CNPJ formatado", "Cliente"),
            new Campo("cliente_tipo_documento", "\"CPF\" ou \"CNPJ\"", "Cliente"),
            new Campo("cliente_rg", "RG com órgão emissor", "Cliente"),
            new Campo("cliente_nacionalidade", "Nacionalidade", "Cliente"),
            new Campo("cliente_estado_civil", "Estado civil", "Cliente"),
            new Campo("cliente_profissao", "Profissão", "Cliente"),
            new Campo("cliente_nascimento", "Data de nascimento", "Cliente"),
            new Campo("cliente_nome_fantasia", "Nome fantasia (PJ)", "Cliente"),
            new Campo("cliente_representante", "Representante legal (PJ)", "Cliente"),
            new Campo("cliente_endereco", "Endereço completo com CEP", "Cliente"),
            new Campo("cliente_cidade", "Cidade", "Cliente"),
            new Campo("cliente_uf", "UF", "Cliente"),
            new Campo("cliente_cep", "CEP", "Cliente"),
            new Campo("cliente_email", "E-mail", "Cliente"),
            new Campo("cliente_telefone", "Celular ou telefone", "Cliente"),
            new Campo("processo_numero", "Número do processo", "Processo"),
            new Campo("processo_vara", "Vara / tribunal", "Processo"),
            new Campo("processo_area", "Área", "Processo"),
            new Campo("processo_parte_contraria", "Parte contrária", "Processo"),
            new Campo("processo_valor_causa", "Valor da causa (R$)", "Processo"),
            new Campo("servico_titulo", "Título do serviço (ou número, no processo judicial)", "Processo"),
            new Campo("servico_tipo", "Tipo (ex.: Análise jurídica, Revisão)", "Processo"),
            new Campo("advogado_nome", "Nome de quem está gerando o documento", "Advogado"),
            new Campo("advogado_oab", "OAB (ex.: OAB/SP nº 123.456)", "Advogado"),
            new Campo("advogado_email", "E-mail", "Advogado"),
            new Campo("advogado_telefone", "Telefone", "Advogado"),
            new Campo("cidade", "Cidade informada ao gerar (local da assinatura)", "Data e local"),
            new Campo("data_hoje", "Data de hoje (07/12/2026)", "Data e local"),
            new Campo("data_extenso", "Data por extenso (7 de dezembro de 2026)", "Data e local"),
            new Campo("recibo_valor", "Valor recebido (R$ 1.500,00)", "Recibo"),
            new Campo("recibo_valor_extenso", "Valor por extenso (mil e quinhentos reais)", "Recibo"),
            new Campo("recibo_referente", "A que se refere (descrição do lançamento)", "Recibo"),
            new Campo("recibo_data", "Data do pagamento (dd/mm/aaaa)", "Recibo"),
            new Campo("recibo_data_extenso", "Data do pagamento por extenso", "Recibo"));

    public static final Set<String> CHAVES = TODOS.stream().map(Campo::chave).collect(java.util.stream.Collectors.toUnmodifiableSet());

    private static final String[] MESES = {"janeiro", "fevereiro", "março", "abril", "maio", "junho", "julho",
            "agosto", "setembro", "outubro", "novembro", "dezembro"};

    /** Valores dos campos automaticos. Campos sem dado ficam de fora (viram "____" no documento). */
    public static Map<String, String> valores(Cliente c, Processo p, Usuario adv, String cidade) {
        var v = new HashMap<String, String>();
        LocalDate hoje = LocalDate.now();
        put(v, "data_hoje", hoje.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        put(v, "data_extenso", porExtenso(hoje));
        put(v, "cidade", cidade);

        if (adv != null) {
            put(v, "advogado_nome", adv.getNome());
            if (adv.getOabNumero() != null && !adv.getOabNumero().isBlank()) {
                put(v, "advogado_oab", "OAB/" + (adv.getUf() == null ? "" : adv.getUf()) + " nº " + oab(adv.getOabNumero()));
            }
            put(v, "advogado_email", adv.getEmail());
            put(v, "advogado_telefone", telefone(adv.getTelefone()));
        }

        if (c != null) {
            boolean pj = c.getTipo() == Cliente.Tipo.PJ;
            put(v, "cliente_nome", c.getNome());
            put(v, "cliente_tipo_documento", pj ? "CNPJ" : "CPF");
            put(v, "cliente_documento", documento(c.getDocumento()));
            String rg = c.getRg() == null ? null : c.getRg() + (c.getRgOrgao() != null ? " " + c.getRgOrgao() : "");
            put(v, "cliente_rg", rg);
            put(v, "cliente_nacionalidade", c.getNacionalidade());
            put(v, "cliente_estado_civil", c.getEstadoCivil());
            put(v, "cliente_profissao", c.getProfissao());
            put(v, "cliente_nascimento", c.getDataNascimento() == null ? null : c.getDataNascimento().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
            put(v, "cliente_nome_fantasia", c.getNomeFantasia());
            put(v, "cliente_representante", c.getRepresentanteLegal());
            put(v, "cliente_endereco", endereco(c));
            put(v, "cliente_cidade", c.getCidade());
            put(v, "cliente_uf", c.getUf());
            put(v, "cliente_cep", cep(c.getCep()));
            put(v, "cliente_email", c.getEmail());
            put(v, "cliente_telefone", telefone(c.getCelular() != null ? c.getCelular() : c.getTelefone()));
            put(v, "cliente_qualificacao", qualificacao(c, rg));
        }

        if (p != null) {
            put(v, "processo_numero", p.getNumero());
            put(v, "servico_tipo", p.getTipo().rotulo);
            put(v, "servico_titulo", p.referencia());
            put(v, "processo_vara", p.getVara());
            put(v, "processo_area", p.getArea());
            put(v, "processo_parte_contraria", p.getParteContraria());
            put(v, "processo_valor_causa", moeda(p.getValorCausa()));
        }
        return v;
    }

    /** Campos do recibo de um lancamento recebido (Gerar recibo, no financeiro do cliente). */
    public static Map<String, String> recibo(Lancamento l) {
        var v = new HashMap<String, String>();
        LocalDate data = l.getPagoEm() != null ? l.getPagoEm() : LocalDate.now();
        put(v, "recibo_valor", moeda(l.getValor()));
        put(v, "recibo_valor_extenso", Extenso.reais(l.getValor()));
        put(v, "recibo_referente", l.getDescricao());
        put(v, "recibo_data", data.format(DateTimeFormatter.ofPattern("dd/MM/yyyy")));
        put(v, "recibo_data_extenso", porExtenso(data));
        return v;
    }

    static String porExtenso(LocalDate d) {
        return d.getDayOfMonth() + " de " + MESES[d.getMonthValue() - 1] + " de " + d.getYear();
    }

    /**
     * Ex.: "JOAO DA SILVA, brasileiro(a), casado(a), motorista, portador(a) do RG nº ..., inscrito(a) no CPF sob o nº ...,
     * residente e domiciliado(a) na Rua ..." (termos neutros; ajuste o genero no Word se quiser).
     */
    static String qualificacao(Cliente c, String rg) {
        var partes = new ArrayList<String>();
        if (c.getTipo() == Cliente.Tipo.PJ) {
            partes.add(c.getNome().toUpperCase(Locale.ROOT));
            partes.add("pessoa jurídica de direito privado");
            if (c.getDocumento() != null) partes.add("inscrita no CNPJ sob o nº " + documento(c.getDocumento()));
            String end = endereco(c);
            if (end != null) partes.add("com sede na " + end);
            if (c.getRepresentanteLegal() != null) partes.add("neste ato representada por " + c.getRepresentanteLegal());
        } else {
            partes.add(c.getNome().toUpperCase(Locale.ROOT));
            if (c.getNacionalidade() != null) partes.add(c.getNacionalidade().toLowerCase(Locale.ROOT));
            if (c.getEstadoCivil() != null) partes.add(c.getEstadoCivil().toLowerCase(Locale.ROOT));
            if (c.getProfissao() != null) partes.add(c.getProfissao().toLowerCase(Locale.ROOT));
            if (rg != null) partes.add("portador(a) do RG nº " + rg);
            if (c.getDocumento() != null) partes.add("inscrito(a) no CPF sob o nº " + documento(c.getDocumento()));
            if (c.getEmail() != null) partes.add("e-mail " + c.getEmail());
            String end = endereco(c);
            if (end != null) partes.add("residente e domiciliado(a) na " + end);
        }
        return String.join(", ", partes);
    }

    static String endereco(Cliente c) {
        if (c.getLogradouro() == null && c.getCidade() == null) return null;
        var sb = new StringBuilder();
        if (c.getLogradouro() != null) {
            sb.append(c.getLogradouro());
            if (c.getNumero() != null) sb.append(", nº ").append(c.getNumero());
            if (c.getComplemento() != null) sb.append(", ").append(c.getComplemento());
        }
        if (c.getBairro() != null) sb.append(sb.isEmpty() ? "" : ", ").append(c.getBairro());
        if (c.getCidade() != null) sb.append(sb.isEmpty() ? "" : ", ").append(c.getCidade()).append(c.getUf() != null ? "/" + c.getUf() : "");
        if (c.getCep() != null) sb.append(", CEP ").append(cep(c.getCep()));
        return sb.toString();
    }

    static String documento(String doc) {
        if (doc == null) return null;
        String d = doc.replaceAll("\\D", "");
        if (d.length() == 11) return d.replaceFirst("(\\d{3})(\\d{3})(\\d{3})(\\d{2})", "$1.$2.$3-$4");
        if (d.length() == 14) return d.replaceFirst("(\\d{2})(\\d{3})(\\d{3})(\\d{4})(\\d{2})", "$1.$2.$3/$4-$5");
        return doc;
    }

    static String cep(String cep) {
        if (cep == null) return null;
        String d = cep.replaceAll("\\D", "");
        return d.length() == 8 ? d.substring(0, 5) + "-" + d.substring(5) : cep;
    }

    static String telefone(String tel) {
        if (tel == null) return null;
        String d = tel.replaceAll("\\D", "");
        if (d.length() == 11) return d.replaceFirst("(\\d{2})(\\d{5})(\\d{4})", "($1) $2-$3");
        if (d.length() == 10) return d.replaceFirst("(\\d{2})(\\d{4})(\\d{4})", "($1) $2-$3");
        return tel;
    }

    /** 123456 -> 123.456 */
    static String oab(String numero) {
        String d = numero.replaceAll("\\D", "");
        if (d.isEmpty() || !d.equals(numero.trim())) return numero.trim();
        return String.format(Locale.ROOT, "%,d", Long.parseLong(d)).replace(',', '.');
    }

    static String moeda(BigDecimal valor) {
        return valor == null ? null : NumberFormat.getCurrencyInstance(Locale.of("pt", "BR")).format(valor);
    }

    private static void put(Map<String, String> v, String chave, String valor) {
        if (valor != null && !valor.isBlank()) v.put(chave, valor.trim());
    }
}

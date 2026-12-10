package br.com.projetoadv.auth;

import java.util.Set;

/** Validacoes de documentos e dados brasileiros. */
public final class Documentos {

    public static final Set<String> UFS = Set.of(
            "AC", "AL", "AP", "AM", "BA", "CE", "DF", "ES", "GO", "MA", "MT", "MS", "MG", "PA",
            "PB", "PR", "PE", "PI", "RJ", "RN", "RS", "RO", "RR", "SC", "SP", "SE", "TO");

    private Documentos() {}

    /** Minusculas e sem acentos, para comparar nomes. */
    public static String normalizar(String s) {
        if (s == null) return "";
        return java.text.Normalizer.normalize(s, java.text.Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .trim();
    }

    /** Remove tudo que nao for digito; null/vazio vira null. */
    public static String digitos(String valor) {
        if (valor == null) return null;
        String d = valor.replaceAll("\\D", "");
        return d.isEmpty() ? null : d;
    }

    /** Valida CPF pelos digitos verificadores. Recebe somente digitos. */
    public static boolean cpfValido(String cpf) {
        if (cpf == null || cpf.length() != 11 || cpf.chars().distinct().count() == 1) return false;
        for (int pos = 9; pos <= 10; pos++) {
            int soma = 0;
            for (int i = 0; i < pos; i++) soma += (cpf.charAt(i) - '0') * (pos + 1 - i);
            int dv = (soma * 10) % 11 % 10;
            if (dv != cpf.charAt(pos) - '0') return false;
        }
        return true;
    }

    /** Valida CNPJ (14 digitos) pelos digitos verificadores. */
    public static boolean cnpjValido(String cnpj) {
        if (cnpj == null || cnpj.length() != 14 || cnpj.chars().distinct().count() == 1) return false;
        int[] pesos = {6, 5, 4, 3, 2, 9, 8, 7, 6, 5, 4, 3, 2};
        for (int pos = 12; pos <= 13; pos++) {
            int soma = 0;
            for (int i = 0; i < pos; i++) soma += (cnpj.charAt(i) - '0') * pesos[i + 13 - pos];
            int resto = soma % 11;
            int dv = resto < 2 ? 0 : 11 - resto;
            if (dv != cnpj.charAt(pos) - '0') return false;
        }
        return true;
    }

    /** Telefone com DDD: 10 (fixo) ou 11 (celular) digitos. */
    public static boolean telefoneValido(String tel) {
        return tel != null && (tel.length() == 10 || tel.length() == 11);
    }
}

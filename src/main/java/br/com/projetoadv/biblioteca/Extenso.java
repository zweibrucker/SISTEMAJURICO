package br.com.projetoadv.biblioteca;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;

/** Valor em reais por extenso, para recibos: 1500.00 -> "mil e quinhentos reais". */
public final class Extenso {

    private Extenso() {}

    private static final String[] UNIDADES = {"zero", "um", "dois", "três", "quatro", "cinco", "seis", "sete", "oito", "nove",
            "dez", "onze", "doze", "treze", "quatorze", "quinze", "dezesseis", "dezessete", "dezoito", "dezenove"};
    private static final String[] DEZENAS = {"", "", "vinte", "trinta", "quarenta", "cinquenta", "sessenta", "setenta", "oitenta", "noventa"};
    private static final String[] CENTENAS = {"", "cento", "duzentos", "trezentos", "quatrocentos", "quinhentos", "seiscentos",
            "setecentos", "oitocentos", "novecentos"};
    /** {singular, plural} de cada grupo de tres digitos, a partir dos milhares. */
    private static final String[][] GRUPOS = {{"mil", "mil"}, {"milhão", "milhões"}, {"bilhão", "bilhões"}};

    public static String reais(BigDecimal valor) {
        if (valor == null) return null;
        var v = valor.setScale(2, RoundingMode.HALF_UP).abs();
        long inteiro = v.longValue();
        int centavos = v.remainder(BigDecimal.ONE).movePointRight(2).intValue();
        if (inteiro >= 1_000_000_000_000L) throw new IllegalArgumentException("Valor grande demais para escrever por extenso.");

        String reais = null;
        if (inteiro > 0) {
            reais = numero(inteiro);
            // "um milhão de reais", mas "um milhão e cem reais"
            boolean redondo = inteiro >= 1_000_000 && inteiro % 1_000_000 == 0;
            reais += (redondo ? " de " : " ") + (inteiro == 1 ? "real" : "reais");
        }
        String cents = centavos == 0 ? null : numero(centavos) + (centavos == 1 ? " centavo" : " centavos");
        if (reais == null && cents == null) return "zero real";
        if (reais == null) return cents;
        return cents == null ? reais : reais + " e " + cents;
    }

    /** Numero inteiro por extenso (0 a 999.999.999.999). */
    static String numero(long n) {
        if (n == 0) return UNIDADES[0];
        var grupos = new ArrayList<Integer>(); // do menor para o maior
        for (long r = n; r > 0; r /= 1000) grupos.add((int) (r % 1000));

        var partes = new ArrayList<String>();
        int valorDoUltimo = 0;
        for (int i = grupos.size() - 1; i >= 0; i--) {
            int g = grupos.get(i);
            if (g == 0) continue;
            String texto;
            if (i == 0) texto = ate999(g);
            else if (i == 1) texto = g == 1 ? "mil" : ate999(g) + " mil";
            else texto = ate999(g) + " " + GRUPOS[i - 1][g == 1 ? 0 : 1];
            partes.add(texto);
            valorDoUltimo = g;
        }
        // "e" antes do ultimo grupo quando ele e menor que 100 ou centena redonda:
        // "mil e quinhentos", "um milhão e quinhentos mil"; senao "mil duzentos e trinta"
        var sb = new StringBuilder(partes.getFirst());
        for (int k = 1; k < partes.size(); k++) {
            boolean ultimo = k == partes.size() - 1;
            sb.append(!ultimo ? ", " : valorDoUltimo < 100 || valorDoUltimo % 100 == 0 ? " e " : " ").append(partes.get(k));
        }
        return sb.toString();
    }

    private static String ate999(int n) {
        if (n == 100) return "cem";
        var partes = new ArrayList<String>();
        if (n >= 100) partes.add(CENTENAS[n / 100]);
        int resto = n % 100;
        if (resto >= 20) {
            partes.add(DEZENAS[resto / 10]);
            if (resto % 10 != 0) partes.add(UNIDADES[resto % 10]);
        } else if (resto > 0) {
            partes.add(UNIDADES[resto]);
        }
        return String.join(" e ", partes);
    }
}

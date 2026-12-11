package br.com.projetoadv.biblioteca;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ExtensoTest {

    private static String r(String v) {
        return Extenso.reais(new BigDecimal(v));
    }

    @Test
    void valoresComuns() {
        assertEquals("um real", r("1"));
        assertEquals("cinquenta centavos", r("0.50"));
        assertEquals("dois reais e cinco centavos", r("2.05"));
        assertEquals("cem reais", r("100"));
        assertEquals("cento e um reais", r("101"));
        assertEquals("mil reais", r("1000"));
        assertEquals("mil e quinhentos reais", r("1500"));
        assertEquals("mil duzentos e trinta e quatro reais e cinquenta e seis centavos", r("1234.56"));
        assertEquals("dois mil e dez reais", r("2010"));
        assertEquals("quinze mil reais", r("15000"));
        assertEquals("trezentos e trinta e três reais e trinta e quatro centavos", r("333.34"));
    }

    @Test
    void milhoes() {
        assertEquals("um milhão de reais", r("1000000"));
        assertEquals("dois milhões de reais", r("2000000"));
        assertEquals("um milhão e quinhentos mil reais", r("1500000"));
        assertEquals("um milhão, duzentos mil e trezentos reais", r("1200300"));
        assertEquals("um milhão e cem reais", r("1000100"));
    }
}

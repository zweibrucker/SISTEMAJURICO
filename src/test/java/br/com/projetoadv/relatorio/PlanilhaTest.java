package br.com.projetoadv.relatorio;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

class PlanilhaTest {

    @Test
    void referenciasDeCelula() {
        assertEquals("A1", Planilha.ref(0, 1));
        assertEquals("Z9", Planilha.ref(25, 9));
        assertEquals("AA2", Planilha.ref(26, 2));
        assertEquals("AZ3", Planilha.ref(51, 3));
    }

    @Test
    void textoSeguroParaXml() {
        assertEquals("Silva &amp; Souza &lt;Ltda&gt; &quot;ME&quot;", Planilha.xml("Silva & Souza <Ltda> \"ME\"\u0007"));
    }
}

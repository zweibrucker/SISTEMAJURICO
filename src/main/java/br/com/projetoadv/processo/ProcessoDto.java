package br.com.projetoadv.processo;

import br.com.projetoadv.model.Processo;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * Processo ou servico como o frontend recebe. Montar dentro de uma transacao (relacionamentos LAZY).
 * referencia = numero no judicial, titulo nos servicos (o que aparece nas listas).
 */
public record ProcessoDto(
        Long id, String tipo, String tipoRotulo, String numero, String titulo, String referencia,
        Long clienteId, String clienteNome,
        Long responsavelId, String responsavelNome,
        String area, String vara, String parteContraria, String posicao, BigDecimal valorCausa,
        String descricao, String status, LocalDate proximoPrazo, String descricaoPrazo, LocalDateTime criadoEm) {

    public static ProcessoDto de(Processo p) {
        var r = p.getResponsavel();
        return new ProcessoDto(
                p.getId(), p.getTipo().name(), p.getTipo().rotulo, p.getNumero(), p.getTitulo(), p.referencia(),
                p.getCliente().getId(), p.getCliente().getNome(),
                r == null ? null : r.getId(), r == null ? null : r.getNome(),
                p.getArea(), p.getVara(), p.getParteContraria(), p.getPosicao(), p.getValorCausa(),
                p.getDescricao(), p.getStatus().name(), p.getProximoPrazo(), p.getDescricaoPrazo(), p.getCriadoEm());
    }
}

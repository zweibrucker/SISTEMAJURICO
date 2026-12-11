package br.com.projetoadv.agenda;

import br.com.projetoadv.model.Evento;

import java.time.LocalDateTime;

/** Atividade da agenda como o frontend recebe. */
public record AtividadeDto(
        Long id, String titulo, String descricao, String tipo,
        LocalDateTime inicio, LocalDateTime fim, String local, boolean concluido,
        Long responsavelId, String responsavelNome,
        Long processoId, String processoNumero,
        Long clienteId, String clienteNome,
        String criadoPorNome) {

    /** Deve ser chamado dentro de uma transacao (acessa relacionamentos LAZY). */
    public static AtividadeDto de(Evento e) {
        var r = e.getResponsavel();
        var p = e.getProcesso();
        var c = e.getCriadoPor();
        // Cliente da atividade; se nao houver, o do processo vinculado
        var cliente = e.getCliente() != null ? e.getCliente() : (p == null ? null : p.getCliente());
        return new AtividadeDto(
                e.getId(), e.getTitulo(), e.getDescricao(), e.getTipo().name(),
                e.getInicio(), e.getFim(), e.getLocal(), e.isConcluido(),
                r == null ? null : r.getId(), r == null ? null : r.getNome(),
                p == null ? null : p.getId(), p == null ? null : p.referenciaComTipo(),
                cliente == null ? null : cliente.getId(), cliente == null ? null : cliente.getNome(),
                c == null ? null : c.getNome());
    }
}

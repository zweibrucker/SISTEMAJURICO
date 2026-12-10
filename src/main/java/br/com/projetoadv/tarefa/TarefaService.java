package br.com.projetoadv.tarefa;

import br.com.projetoadv.model.Tarefa;
import br.com.projetoadv.repository.SubTarefaRepository;
import br.com.projetoadv.repository.TarefaAnexoRepository;
import br.com.projetoadv.repository.TarefaComentarioRepository;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;

/** Monta TarefaDto em lote (contagens com poucas consultas). Chamar dentro de uma transacao. */
@RequiredArgsConstructor
@Service
public class TarefaService {

    private final SubTarefaRepository subtarefas;
    private final TarefaComentarioRepository comentarios;
    private final TarefaAnexoRepository anexos;

    public List<TarefaDto> dtos(List<Tarefa> lista) {
        if (lista.isEmpty()) return List.of();
        var ids = lista.stream().map(Tarefa::getId).toList();
        Map<Long, long[]> n = new HashMap<>(); // [subtarefas, feitas, comentarios, anexos]
        for (Object[] r : subtarefas.contagens(ids)) {
            var v = n.computeIfAbsent((Long) r[0], k -> new long[4]);
            v[0] = ((Number) r[1]).longValue();
            v[1] = r[2] == null ? 0 : ((Number) r[2]).longValue();
        }
        for (Object[] r : comentarios.contagens(ids)) n.computeIfAbsent((Long) r[0], k -> new long[4])[2] = ((Number) r[1]).longValue();
        for (Object[] r : anexos.contagens(ids)) n.computeIfAbsent((Long) r[0], k -> new long[4])[3] = ((Number) r[1]).longValue();

        return lista.stream().map(t -> {
            long[] v = n.get(t.getId());
            return TarefaDto.de(t, v == null ? TarefaDto.Contagem.ZERO : new TarefaDto.Contagem(v[0], v[1], v[2], v[3]));
        }).toList();
    }

    public TarefaDto dto(Tarefa t) {
        return dtos(List.of(t)).getFirst();
    }
}

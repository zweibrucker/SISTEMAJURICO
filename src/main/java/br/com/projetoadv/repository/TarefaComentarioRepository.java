package br.com.projetoadv.repository;

import br.com.projetoadv.model.TarefaComentario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface TarefaComentarioRepository extends JpaRepository<TarefaComentario, Long> {

    List<TarefaComentario> findByTarefaIdOrderByCriadoEmAscIdAsc(Long tarefaId);

    /** [tarefaId, quantidade] por tarefa. */
    @Query("select c.tarefa.id, count(c) from TarefaComentario c where c.tarefa.id in :ids group by c.tarefa.id")
    List<Object[]> contagens(Collection<Long> ids);

    void deleteByTarefaId(Long tarefaId);
}

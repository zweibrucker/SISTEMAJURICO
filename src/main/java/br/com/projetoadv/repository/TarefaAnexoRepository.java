package br.com.projetoadv.repository;

import br.com.projetoadv.model.TarefaAnexo;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface TarefaAnexoRepository extends JpaRepository<TarefaAnexo, Long> {

    List<TarefaAnexo> findByTarefaIdOrderByEnviadoEmDesc(Long tarefaId);

    /** [tarefaId, quantidade] por tarefa. */
    @Query("select a.tarefa.id, count(a) from TarefaAnexo a where a.tarefa.id in :ids group by a.tarefa.id")
    List<Object[]> contagens(Collection<Long> ids);
}

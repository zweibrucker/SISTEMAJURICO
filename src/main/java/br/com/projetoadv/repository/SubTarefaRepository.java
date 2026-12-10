package br.com.projetoadv.repository;

import br.com.projetoadv.model.SubTarefa;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;

public interface SubTarefaRepository extends JpaRepository<SubTarefa, Long> {

    List<SubTarefa> findByTarefaIdOrderByOrdemAscIdAsc(Long tarefaId);

    /** [tarefaId, total, concluidas] por tarefa. */
    @Query("""
            select s.tarefa.id, count(s), sum(case when s.concluida = true then 1 else 0 end)
            from SubTarefa s where s.tarefa.id in :ids group by s.tarefa.id""")
    List<Object[]> contagens(Collection<Long> ids);

    @Query("select coalesce(max(s.ordem), 0) from SubTarefa s where s.tarefa.id = :tarefaId")
    int maiorOrdem(Long tarefaId);

    void deleteByTarefaId(Long tarefaId);
}

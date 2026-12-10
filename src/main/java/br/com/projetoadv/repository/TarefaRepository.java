package br.com.projetoadv.repository;

import br.com.projetoadv.model.Tarefa;
import br.com.projetoadv.model.Usuario;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public interface TarefaRepository extends JpaRepository<Tarefa, Long> {

    long countByStatusNot(Tarefa.Status status);

    long countByClienteIdAndStatusNot(Long clienteId, Tarefa.Status status);

    List<Tarefa> findTop8ByStatusNotOrderByPrazoAsc(Tarefa.Status status);

    List<Tarefa> findByClienteIdOrderByStatusAscPrazoAsc(Long clienteId);

    List<Tarefa> findByProcessoIdOrderByStatusAscPrazoAsc(Long processoId);

    long countByAtribuidoAAndStatusNot(Usuario usuario, Tarefa.Status status);

    long countByAtribuidoAAndStatusAndConcluidaEmAfter(Usuario usuario, Tarefa.Status status, LocalDateTime depoisDe);

    /** Tarefas com prazo final ou prazo fatal dentro do periodo (para a agenda). */
    @Query("select t from Tarefa t where t.prazo between :de and :ate or t.prazoFatal between :de and :ate")
    List<Tarefa> comPrazoEntre(@Param("de") LocalDate de, @Param("ate") LocalDate ate);
}

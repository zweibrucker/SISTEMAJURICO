package br.com.projetoadv.repository;

import br.com.projetoadv.model.Publicacao;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface PublicacaoRepository extends JpaRepository<Publicacao, Long> {

    boolean existsByDjenId(Long djenId);

    List<Publicacao> findByLidaFalseOrderByDataDesc();

    List<Publicacao> findTop200ByOrderByDataDescIdDesc();

    List<Publicacao> findByProcessoIsNullAndNumeroProcessoIsNotNull();

    List<Publicacao> findByProcessoIdOrderByDataDesc(Long processoId);

    /** Ao excluir um processo, as publicacoes continuam, so sem o vinculo. */
    @Modifying
    @Query("update Publicacao p set p.processo = null where p.processo.id = ?1")
    void desvincularProcesso(Long processoId);

    /** Ao excluir uma tarefa, a intimacao continua, so sem o vinculo. */
    @Modifying
    @Query("update Publicacao p set p.tarefa = null where p.tarefa.id = ?1")
    void desvincularTarefa(Long tarefaId);
}

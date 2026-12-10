package br.com.projetoadv.repository;

import br.com.projetoadv.model.Evento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;

public interface EventoRepository extends JpaRepository<Evento, Long> {

    /** Atividades com inicio em [de, ate). */
    List<Evento> findByInicioGreaterThanEqualAndInicioLessThanOrderByInicioAsc(LocalDateTime de, LocalDateTime ate);

    /** Idem, filtrando pelo responsavel. */
    List<Evento> findByResponsavelIdAndInicioGreaterThanEqualAndInicioLessThanOrderByInicioAsc(
            Long responsavelId, LocalDateTime de, LocalDateTime ate);

    /** Proximas atividades de um cliente (vinculadas a ele ou a um processo dele). */
    @Query("""
            select e from Evento e left join e.processo p
            where (e.cliente.id = :clienteId or p.cliente.id = :clienteId) and e.inicio >= :desde
            order by e.inicio asc""")
    List<Evento> proximasDoCliente(Long clienteId, LocalDateTime desde);

    /** Todas as atividades de um cliente (diretas ou via processo dele), mais recentes primeiro. */
    @Query("""
            select e from Evento e left join e.processo p
            where e.cliente.id = :clienteId or p.cliente.id = :clienteId
            order by e.inicio desc""")
    List<Evento> doCliente(Long clienteId);

    List<Evento> findByProcessoIdOrderByInicioDesc(Long processoId);
}

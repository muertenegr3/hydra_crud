package com.example.hydra_Crud.app.Repository;

import com.example.hydra_Crud.app.Entity.HistorialBpm;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Slice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.rest.core.annotation.RepositoryRestResource;

import java.time.LocalDateTime;
import java.util.List;

@RepositoryRestResource(path = "historial-bpm")
public interface HistorialBpmRepository extends JpaRepository<HistorialBpm, Long> {
    List<HistorialBpm> findByFechaBefore(LocalDateTime fecha);
    void deleteByFechaBefore(LocalDateTime fecha);
    List<HistorialBpm> findTop500ByRunPOrderByFechaDesc(String runP);

    Slice<HistorialBpm> findByRunP(String runP, Pageable pageable);

    Slice<HistorialBpm> findByRunPAndFechaGreaterThanEqual(
            String runP, LocalDateTime desde, Pageable pageable);

    Slice<HistorialBpm> findByRunPAndFechaLessThanEqual(
            String runP, LocalDateTime hasta, Pageable pageable);

    Slice<HistorialBpm> findByRunPAndFechaBetween(
            String runP, LocalDateTime desde, LocalDateTime hasta, Pageable pageable);
}

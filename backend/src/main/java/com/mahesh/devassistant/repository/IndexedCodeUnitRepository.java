package com.mahesh.devassistant.repository;

import com.mahesh.devassistant.domain.IndexedCodeUnit;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface IndexedCodeUnitRepository extends JpaRepository<IndexedCodeUnit, UUID> {
    List<IndexedCodeUnit> findByFilePathOrderByStartLineAsc(String filePath);
    List<IndexedCodeUnit> findBySymbolNameContainingIgnoreCase(String symbol);
    void deleteByFilePath(String filePath);
}

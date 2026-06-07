package hoandh.dev.lyndiai.image.repository;

import hoandh.dev.lyndiai.image.model.ImageMetadata;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface ImageMetadataRepository extends JpaRepository<ImageMetadata, UUID> {
    List<ImageMetadata> findByClientIdOrderByCreatedAtDesc(UUID clientId);
    long countByClientIdAndCreatedAtAfter(UUID clientId, Instant timestamp);
}

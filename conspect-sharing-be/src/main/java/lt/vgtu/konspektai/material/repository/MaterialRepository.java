package lt.vgtu.konspektai.material.repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

import lt.vgtu.konspektai.material.domain.MaterialForm;
import lt.vgtu.konspektai.material.domain.MaterialStatus;
import lt.vgtu.konspektai.material.entity.MaterialEntity;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MaterialRepository extends JpaRepository<MaterialEntity, UUID> {

    /** Paieška pagal raktinius žodžius pavadinime ir aprašyme bei klasifikacijos filtrus (3FR). */
    @Query("""
            select m from MaterialEntity m
            where m.status = lt.vgtu.konspektai.material.domain.MaterialStatus.PUBLISHED
              and (lower(m.title) like :q or lower(coalesce(m.description, '')) like :q)
              and (:anyType = true or m.typeId = :typeId)
              and (:anyTopic = true or m.topicId in :topicIds)
            """)
    Page<MaterialEntity> search(@Param("q") String q,
                          @Param("anyType") boolean anyType,
                          @Param("typeId") UUID typeId,
                          @Param("anyTopic") boolean anyTopic,
                          @Param("topicIds") Collection<UUID> topicIds,
                          Pageable pageable);

    List<MaterialEntity> findByAuthorIdAndStatusNotOrderByUpdatedAtDesc(UUID authorId, MaterialStatus status);

    List<MaterialEntity> findByAuthorIdAndFormAndStatusNotOrderByUpdatedAtDesc(UUID authorId, MaterialForm form, MaterialStatus status);

    List<MaterialEntity> findByFormAndStatusNotOrderByUpdatedAtDesc(MaterialForm form, MaterialStatus status);

    List<MaterialEntity> findByAuthorIdAndStatus(UUID authorId, MaterialStatus status);

    List<MaterialEntity> findByAuthorId(UUID authorId);
}

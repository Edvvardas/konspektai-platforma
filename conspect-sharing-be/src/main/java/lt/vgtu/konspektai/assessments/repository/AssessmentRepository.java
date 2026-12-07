package lt.vgtu.konspektai.assessments.repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

import lt.vgtu.konspektai.assessments.domain.Assessment;
import lt.vgtu.konspektai.assessments.entity.AssessmentEntity;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AssessmentRepository extends JpaRepository<AssessmentEntity, UUID> {

    /** Vartotojui matomi atsiskaitymai: asmeniniai – tik savi, grupės – tik savo grupių. */
    @Query("""
            select a from AssessmentEntity a
            where a.status = lt.vgtu.konspektai.assessments.domain.Assessment.Status.SCHEDULED
              and a.dueAt >= :from and a.dueAt < :to
              and ((a.visibility = lt.vgtu.konspektai.assessments.domain.Assessment.Visibility.PERSONAL and a.authorId = :userId)
                or (a.visibility = lt.vgtu.konspektai.assessments.domain.Assessment.Visibility.GROUP and a.groupId in :groupIds))
            order by a.dueAt asc
            """)
    List<AssessmentEntity> visible(@Param("userId") UUID userId, @Param("groupIds") Collection<UUID> groupIds,
                             @Param("from") Instant from, @Param("to") Instant to);

    /** Administratoriui matomi atsiskaitymai: visi grupių įrašai ir asmeniniai – tik savi. */
    @Query("""
            select a from AssessmentEntity a
            where a.status = lt.vgtu.konspektai.assessments.domain.Assessment.Status.SCHEDULED
              and a.dueAt >= :from and a.dueAt < :to
              and ((a.visibility = lt.vgtu.konspektai.assessments.domain.Assessment.Visibility.PERSONAL and a.authorId = :userId)
                or a.visibility = lt.vgtu.konspektai.assessments.domain.Assessment.Visibility.GROUP)
            order by a.dueAt asc
            """)
    List<AssessmentEntity> visibleToAdmin(@Param("userId") UUID userId, @Param("from") Instant from,
                                          @Param("to") Instant to);

    List<AssessmentEntity> findByStatusAndDueAtBetween(Assessment.Status status, Instant from, Instant to);

    List<AssessmentEntity> findByAuthorId(UUID authorId);

    List<AssessmentEntity> findByAuthorIdAndVisibility(UUID authorId, Assessment.Visibility visibility);
}

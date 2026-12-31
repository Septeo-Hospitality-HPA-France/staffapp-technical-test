package com.staffapp.housekeeping.cleaning;

import jakarta.persistence.criteria.Predicate;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface CleaningTaskRepository
        extends JpaRepository<CleaningTask, Long>, JpaSpecificationExecutor<CleaningTask> {

    Optional<CleaningTask> findByIdAndEstablishmentId(Long id, Long establishmentId);

    boolean existsByRoomIdAndStatusIn(Long roomId, Collection<CleaningTaskStatus> statuses);

    /**
     * Reads the room and the assignee of the tasks in the same query, instead of one query per task.
     */
    @Override
    @EntityGraph(attributePaths = {"room", "assignee"})
    Page<CleaningTask> findAll(Specification<CleaningTask> specification, Pageable pageable);

    /**
     * The tasks of an establishment, of a day and with a status when they are given. The query only filters on the
     * given criteria, so that PostgreSQL can use the matching index.
     */
    static Specification<CleaningTask> matching(Long establishmentId, LocalDate date, CleaningTaskStatus status) {
        return (task, query, builder) -> {
            var predicates = new ArrayList<Predicate>();
            predicates.add(builder.equal(task.get("establishment").get("id"), establishmentId));
            if (date != null) {
                predicates.add(builder.equal(task.get("scheduledDate"), date));
            }
            if (status != null) {
                predicates.add(builder.equal(task.get("status"), status));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }
}

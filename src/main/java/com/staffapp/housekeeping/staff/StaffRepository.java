package com.staffapp.housekeeping.staff;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface StaffRepository extends JpaRepository<Staff, Long> {

    List<Staff> findByEstablishmentIdOrderByFirstName(Long establishmentId);

    Optional<Staff> findByUsername(String username);

    Optional<Staff> findByIdAndEstablishmentId(Long id, Long establishmentId);

    Optional<Staff> findByUsernameAndEstablishmentId(String username, Long establishmentId);
}

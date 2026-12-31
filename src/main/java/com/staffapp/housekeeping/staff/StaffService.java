package com.staffapp.housekeeping.staff;

import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class StaffService {

    private final StaffRepository staffRepository;

    public StaffService(StaffRepository staffRepository) {
        this.staffRepository = staffRepository;
    }

    /**
     * Lists the staff members of an establishment, ordered by first name.
     */
    @Transactional(readOnly = true)
    public List<StaffResponse> findByEstablishment(Long establishmentId) {
        return staffRepository.findByEstablishmentIdOrderByFirstName(establishmentId).stream()
                .map(StaffResponse::from)
                .toList();
    }
}

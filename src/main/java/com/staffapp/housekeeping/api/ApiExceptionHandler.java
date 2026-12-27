package com.staffapp.housekeeping.api;

import com.staffapp.housekeeping.cleaning.CleaningTaskConflictException;
import com.staffapp.housekeeping.cleaning.CleaningTaskNotFoundException;
import com.staffapp.housekeeping.cleaning.PmsNotificationException;
import com.staffapp.housekeeping.cleaning.StaffNotFoundException;
import com.staffapp.housekeeping.room.RoomNotFoundException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler({RoomNotFoundException.class, StaffNotFoundException.class, CleaningTaskNotFoundException.class})
    ProblemDetail notFound(RuntimeException exception) {
        return problem(HttpStatus.NOT_FOUND, exception.getMessage());
    }

    @ExceptionHandler({CleaningTaskConflictException.class, OptimisticLockingFailureException.class})
    ProblemDetail conflict(RuntimeException exception) {
        return problem(HttpStatus.CONFLICT, exception.getMessage());
    }

    @ExceptionHandler(IllegalArgumentException.class)
    ProblemDetail badRequest(IllegalArgumentException exception) {
        return problem(HttpStatus.BAD_REQUEST, exception.getMessage());
    }

    @ExceptionHandler(PmsNotificationException.class)
    ProblemDetail pmsUnavailable(PmsNotificationException exception) {
        return problem(HttpStatus.BAD_GATEWAY, exception.getMessage());
    }

    private ProblemDetail problem(HttpStatus status, String detail) {
        var problem = ProblemDetail.forStatusAndDetail(status, detail);
        problem.setTitle(status.getReasonPhrase());
        return problem;
    }
}

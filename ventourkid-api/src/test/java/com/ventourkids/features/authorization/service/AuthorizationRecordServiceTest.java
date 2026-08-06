package com.ventourkids.features.authorization.service;

import com.ventourkids.common.exception.AppException;
import com.ventourkids.features.authorization.dto.RecordAuthorizationsRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ExtendWith(MockitoExtension.class)
class AuthorizationRecordServiceTest {

    @Mock com.ventourkids.features.authorization.repository.AuthorizationRecordRepository authorizationRecordRepository;
    @Mock com.ventourkids.management.operationplan.repository.OperationPlanRepository operationPlanRepository;
    @Mock com.ventourkids.features.roster.repository.BookingRosterStudentRepository bookingRosterStudentRepository;

    private AuthorizationRecordService service;
    private UUID planId;
    private UUID studentId;
    private UUID actorId;

    @BeforeEach
    void setUp() {
        service = new AuthorizationRecordService(
                authorizationRecordRepository,
                operationPlanRepository,
                bookingRosterStudentRepository);
        planId = UUID.randomUUID();
        studentId = UUID.randomUUID();
        actorId = UUID.randomUUID();
    }

    @Test
    void recordByStaff_disabled() {
        RecordAuthorizationsRequest request = faceRequest(true);

        assertThatThrownBy(() -> service.recordByStaff(planId, actorId, request))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getCode())
                .isEqualTo("AUTHZ_PAPER_DISABLED");
    }

    @Test
    void recordBySchool_disabled() {
        RecordAuthorizationsRequest request = faceRequest(false);

        assertThatThrownBy(() -> service.recordBySchool(planId, actorId, UUID.randomUUID(), request))
                .isInstanceOf(AppException.class)
                .extracting(ex -> ((AppException) ex).getCode())
                .isEqualTo("AUTHZ_PAPER_DISABLED");
    }

    private static RecordAuthorizationsRequest faceRequest(boolean authorized) {
        RecordAuthorizationsRequest request = new RecordAuthorizationsRequest();
        RecordAuthorizationsRequest.Item item = new RecordAuthorizationsRequest.Item();
        item.setRosterStudentId(UUID.randomUUID());
        item.setScope("FACE_ATTENDANCE");
        item.setAuthorized(authorized);
        request.setRecords(List.of(item));
        return request;
    }
}

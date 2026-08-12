package com.ventourkids.security.jwt;

import com.ventourkids.features.identity.repository.AccountPermissionRepository;
import com.ventourkids.features.identity.repository.AccountRoleAssignmentRepository;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void createsAuthoritiesFromLiveDatabaseGrants() throws Exception {
        UUID accountId = UUID.randomUUID();
        JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
        JwtBlacklistService jwtBlacklistService = mock(JwtBlacklistService.class);
        AccountPermissionRepository permissionRepository = mock(AccountPermissionRepository.class);
        AccountRoleAssignmentRepository roleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtTokenProvider, jwtBlacklistService, permissionRepository, roleAssignmentRepository);

        Claims claims = Jwts.claims()
                .subject(accountId.toString())
                .id("jti-1")
                .add("roles", List.of("SALES_STAFF"))
                .add("permissions", List.of("BOOKING_VIEW"))
                .build();
        when(jwtTokenProvider.parse("access-token")).thenReturn(claims);
        when(jwtBlacklistService.isBlacklisted("jti-1")).thenReturn(false);
        when(roleAssignmentRepository.findRoleCodesByAccountId(accountId)).thenReturn(List.of("SALES_STAFF"));
        when(permissionRepository.findPermissionCodesByAccountId(accountId))
                .thenReturn(List.of("BOOKING_VIEW", "ROSTER_VIEW"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer access-token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_SALES_STAFF")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROSTER_VIEW")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("BOOKING_VIEW")));
    }

    @Test
    void createsParentAuthoritiesForMobileMediaIncidentAndAttendance() throws Exception {
        UUID accountId = UUID.randomUUID();
        JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
        JwtBlacklistService jwtBlacklistService = mock(JwtBlacklistService.class);
        AccountPermissionRepository permissionRepository = mock(AccountPermissionRepository.class);
        AccountRoleAssignmentRepository roleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtTokenProvider, jwtBlacklistService, permissionRepository, roleAssignmentRepository);

        Claims claims = Jwts.claims()
                .subject(accountId.toString())
                .id("jti-parent")
                .add("roles", List.of("PARENT"))
                .add("permissions", List.of("PROFILE_READ"))
                .build();
        when(jwtTokenProvider.parse("access-token")).thenReturn(claims);
        when(jwtBlacklistService.isBlacklisted("jti-parent")).thenReturn(false);
        when(roleAssignmentRepository.findRoleCodesByAccountId(accountId)).thenReturn(List.of("PARENT"));
        when(permissionRepository.findPermissionCodesByAccountId(accountId))
                .thenReturn(List.of("MEDIA_UPLOAD", "MEDIA_VIEW", "INCIDENT_REPORT", "INCIDENT_VIEW_CHILD",
                        "ATTENDANCE_OPERATE"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer access-token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_PARENT")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("MEDIA_UPLOAD")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("INCIDENT_REPORT")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ATTENDANCE_OPERATE")));
    }

    @Test
    void createsTeacherAuthoritiesForMobileFaceMediaLivestreamIncidentAndAttendance() throws Exception {
        UUID accountId = UUID.randomUUID();
        JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
        JwtBlacklistService jwtBlacklistService = mock(JwtBlacklistService.class);
        AccountPermissionRepository permissionRepository = mock(AccountPermissionRepository.class);
        AccountRoleAssignmentRepository roleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtTokenProvider, jwtBlacklistService, permissionRepository, roleAssignmentRepository);

        Claims claims = Jwts.claims()
                .subject(accountId.toString())
                .id("jti-teacher")
                .add("roles", List.of("TEACHER"))
                .add("permissions", List.of("PROFILE_READ"))
                .build();
        when(jwtTokenProvider.parse("access-token")).thenReturn(claims);
        when(jwtBlacklistService.isBlacklisted("jti-teacher")).thenReturn(false);
        when(roleAssignmentRepository.findRoleCodesByAccountId(accountId)).thenReturn(List.of("TEACHER"));
        when(permissionRepository.findPermissionCodesByAccountId(accountId))
                .thenReturn(List.of("FACE_ENROLLMENT_CAPTURE", "MEDIA_UPLOAD", "MEDIA_VIEW", "LIVESTREAM_VIEW",
                        "INCIDENT_REPORT", "INCIDENT_VIEW", "ATTENDANCE_OPERATE"));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer access-token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_TEACHER")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("FACE_ENROLLMENT_CAPTURE")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("MEDIA_UPLOAD")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("LIVESTREAM_VIEW")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("INCIDENT_REPORT")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ATTENDANCE_OPERATE")));
    }

    @Test
    void fallsBackToJwtClaimsWhenDatabaseEmpty() throws Exception {
        UUID accountId = UUID.randomUUID();
        JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
        JwtBlacklistService jwtBlacklistService = mock(JwtBlacklistService.class);
        AccountPermissionRepository permissionRepository = mock(AccountPermissionRepository.class);
        AccountRoleAssignmentRepository roleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtTokenProvider, jwtBlacklistService, permissionRepository, roleAssignmentRepository);

        Claims claims = Jwts.claims()
                .subject(accountId.toString())
                .id("jti-2")
                .add("roles", List.of("SALES_STAFF"))
                .add("permissions", List.of("BOOKING_VIEW"))
                .build();
        when(jwtTokenProvider.parse("access-token")).thenReturn(claims);
        when(jwtBlacklistService.isBlacklisted("jti-2")).thenReturn(false);
        when(roleAssignmentRepository.findRoleCodesByAccountId(accountId)).thenReturn(List.of());
        when(permissionRepository.findPermissionCodesByAccountId(accountId)).thenReturn(List.of());

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer access-token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_SALES_STAFF")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("BOOKING_VIEW")));
    }

    @Test
    void mergesJwtPermissionsWhenDatabaseHasRolesOnly() throws Exception {
        UUID accountId = UUID.randomUUID();
        JwtTokenProvider jwtTokenProvider = mock(JwtTokenProvider.class);
        JwtBlacklistService jwtBlacklistService = mock(JwtBlacklistService.class);
        AccountPermissionRepository permissionRepository = mock(AccountPermissionRepository.class);
        AccountRoleAssignmentRepository roleAssignmentRepository = mock(AccountRoleAssignmentRepository.class);
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(
                jwtTokenProvider, jwtBlacklistService, permissionRepository, roleAssignmentRepository);

        Claims claims = Jwts.claims()
                .subject(accountId.toString())
                .id("jti-3")
                .add("roles", List.of("TOUR_GUIDE"))
                .add("permissions", List.of("ATTENDANCE_OPERATE"))
                .build();
        when(jwtTokenProvider.parse("access-token")).thenReturn(claims);
        when(jwtBlacklistService.isBlacklisted("jti-3")).thenReturn(false);
        when(roleAssignmentRepository.findRoleCodesByAccountId(accountId)).thenReturn(List.of("TOUR_GUIDE"));
        when(permissionRepository.findPermissionCodesByAccountId(accountId)).thenReturn(List.of());

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer access-token");
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertNotNull(authentication);
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ROLE_TOUR_GUIDE")));
        assertTrue(authentication.getAuthorities().stream()
                .anyMatch(authority -> authority.getAuthority().equals("ATTENDANCE_OPERATE")));
    }
}

package com.ventourkids.features.identity.repository;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.TourGuideProfile;
import com.ventourkids.management.tourguide.entity.TourGuideStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface TourGuideProfileRepository extends JpaRepository<TourGuideProfile, UUID> {
    Optional<TourGuideProfile> findByAccount_Id(UUID accountId);

    Optional<TourGuideProfile> findByGuideCode(String guideCode);

    // keyword đã là pattern "%...%" viết thường sẵn từ service (KHÔNG dùng CONCAT/`||` với bind
    // param trong JPQL — Hibernate 6 dịch CONCAT thành `||` trên Postgres, khiến param kiểu unknown
    // đứng cạnh `||` bị suy nhầm thành bytea → "function lower(bytea) does not exist").
    @Query("""
        SELECT p FROM TourGuideProfile p JOIN FETCH p.account a
        WHERE (:status IS NULL OR p.status = :status)
          AND (:keyword IS NULL OR LOWER(p.guideCode) LIKE :keyword OR LOWER(a.fullName) LIKE :keyword
               OR LOWER(a.phoneNumber) LIKE :keyword)
        ORDER BY p.guideCode ASC
        """)
    List<TourGuideProfile> search(@Param("status") TourGuideStatus status, @Param("keyword") String keyword);

    /** Account có role TOUR_GUIDE nhưng chưa có tour_guide_profile — nguồn cho màn đăng ký HDV. */
    @Query("""
        SELECT a FROM Account a
        WHERE EXISTS (SELECT 1 FROM AccountRoleAssignment ara
                      WHERE ara.account.id = a.id AND ara.role.code = 'TOUR_GUIDE')
          AND NOT EXISTS (SELECT 1 FROM TourGuideProfile p WHERE p.account.id = a.id)
        ORDER BY a.fullName ASC
        """)
    List<Account> findUnregisteredTourGuideAccounts();

    /** Sinh guide_code từ sequence (cùng transaction với save). */
    @Query(value = "SELECT nextval('tour_guide_code_seq')", nativeQuery = true)
    long nextGuideCodeSeq();
}

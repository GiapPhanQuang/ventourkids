package com.ventourkids.features.schoolregistration.repository;

import com.ventourkids.features.identity.entity.Account;
import com.ventourkids.features.identity.entity.School;
import com.ventourkids.features.identity.entity.SchoolRepresentativeProfile;
import com.ventourkids.features.identity.entity.SchoolRepresentativeRegistrationRequest;
import com.ventourkids.features.schoolregistration.dto.RegistrationRequestFilterDto;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public class RegistrationRequestSpecification {
    public static Specification<SchoolRepresentativeRegistrationRequest> withFilter(RegistrationRequestFilterDto filter) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (filter.status() != null) {
                predicates.add(cb.equal(root.get("status"), filter.status()));
            }
            if (filter.dateFrom() != null) {
                predicates.add(cb.greaterThanOrEqualTo(root.get("createdAt"), filter.dateFrom()));
            }
            if (filter.dateTo() != null) {
                predicates.add(cb.lessThanOrEqualTo(root.get("createdAt"), filter.dateTo()));
            }

            Join<SchoolRepresentativeRegistrationRequest, SchoolRepresentativeProfile> profileJoin = null;
            if (filter.fullName() != null || filter.schoolName() != null) {
                profileJoin = root.join("profile", JoinType.INNER);
                if (filter.fullName() != null) {
                    predicates.add(cb.like(cb.lower(profileJoin.get("fullName")), "%" + filter.fullName().toLowerCase() + "%"));
                }
                if (filter.schoolName() != null) {
                    Join<SchoolRepresentativeProfile, School> schoolJoin = profileJoin.join("school", JoinType.INNER);
                    predicates.add(cb.like(cb.lower(schoolJoin.get("name")), "%" + filter.schoolName().toLowerCase() + "%"));
                }
            }

            if (filter.email() != null || filter.phone() != null) {
                Join<SchoolRepresentativeRegistrationRequest, Account> accountJoin = root.join("account", JoinType.INNER);
                if (filter.email() != null) {
                    predicates.add(cb.like(cb.lower(accountJoin.get("email")), "%" + filter.email().toLowerCase() + "%"));
                }
                if (filter.phone() != null) {
                    predicates.add(cb.like(accountJoin.get("phoneNumber"), "%" + filter.phone() + "%"));
                }
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}

package com.ventourkids.features.identity.config;

import com.ventourkids.features.identity.entity.AccountRole;
import com.ventourkids.features.identity.repository.RoleRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Tour operator staff are the primary incident handlers on the web console.
 * Existing databases only had {@code INCIDENT_VIEW}; this adds {@code INCIDENT_MANAGE}.
 */
@Component
@Order(200)
public class OperatorIncidentManageGrantRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(OperatorIncidentManageGrantRunner.class);
    private static final String INCIDENT_MANAGE = "INCIDENT_MANAGE";

    private final RoleRepository roleRepository;

    public OperatorIncidentManageGrantRunner(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        roleRepository.findByCode(AccountRole.TOUR_OPERATOR_STAFF.name()).ifPresent(role -> {
            List<String> current = role.getPermissions() == null ? List.of() : role.getPermissions();
            if (current.contains(INCIDENT_MANAGE)) {
                return;
            }
            LinkedHashSet<String> next = new LinkedHashSet<>(current);
            next.add(INCIDENT_MANAGE);
            role.setPermissions(new ArrayList<>(next));
            roleRepository.save(role);
            log.info("Granted {} to role {}", INCIDENT_MANAGE, role.getCode());
        });
    }
}

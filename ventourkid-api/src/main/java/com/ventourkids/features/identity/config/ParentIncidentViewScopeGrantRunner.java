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
 * PARENT must use {@code INCIDENT_VIEW_CHILD} only. A mis-seeded {@code INCIDENT_VIEW}
 * on PARENT disables child-scoped tour filtering in {@code IncidentAccessPolicyService}.
 */
@Component
@Order(201)
public class ParentIncidentViewScopeGrantRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(ParentIncidentViewScopeGrantRunner.class);
    private static final String INCIDENT_VIEW = "INCIDENT_VIEW";
    private static final String INCIDENT_VIEW_CHILD = "INCIDENT_VIEW_CHILD";

    private final RoleRepository roleRepository;

    public ParentIncidentViewScopeGrantRunner(RoleRepository roleRepository) {
        this.roleRepository = roleRepository;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        roleRepository.findByCode(AccountRole.PARENT.name()).ifPresent(role -> {
            List<String> current = role.getPermissions() == null ? List.of() : role.getPermissions();
            LinkedHashSet<String> next = new LinkedHashSet<>(current);
            boolean changed = next.remove(INCIDENT_VIEW);
            if (!next.contains(INCIDENT_VIEW_CHILD)) {
                next.add(INCIDENT_VIEW_CHILD);
                changed = true;
            }
            if (!changed) {
                return;
            }
            role.setPermissions(new ArrayList<>(next));
            roleRepository.save(role);
            log.info("Normalized PARENT incident permissions: removed {}, ensured {}",
                    INCIDENT_VIEW, INCIDENT_VIEW_CHILD);
        });
    }
}

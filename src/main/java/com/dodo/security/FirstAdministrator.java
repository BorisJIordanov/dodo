package com.dodo.security;

import com.dodo.common.ConflictException;
import com.dodo.vehicle.UserAccountRepository;
import com.dodo.vehicle.UserRole;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/** Creates the first administrator of a new installation, so that somebody can sign in. */
@Component
class FirstAdministrator implements ApplicationRunner {

    private static final Logger LOG = LoggerFactory.getLogger(FirstAdministrator.class);

    private final UserAccountRepository users;
    private final AccountService accounts;
    private final SecurityProperties properties;

    FirstAdministrator(UserAccountRepository users, AccountService accounts, SecurityProperties properties) {
        this.users = users;
        this.accounts = accounts;
        this.properties = properties;
    }

    @Override
    public void run(ApplicationArguments arguments) {
        if (users.existsByRole(UserRole.ADMIN)) {
            return;
        }
        if (!StringUtils.hasText(properties.adminEmail()) || !StringUtils.hasText(properties.adminPassword())) {
            LOG.warn("There is no administrator yet. Set ADMIN_EMAIL and ADMIN_PASSWORD to create one.");
            return;
        }
        try {
            accounts.create("Administrator", properties.adminEmail(), UserRole.ADMIN, properties.adminPassword());
            LOG.info("Created the first administrator");
        } catch (ConflictException | DataIntegrityViolationException alreadyThere) {
            // Several copies of dodo may start together on one empty database. The first one wins.
            if (!users.existsByRole(UserRole.ADMIN)) {
                throw alreadyThere;
            }
        }
    }
}

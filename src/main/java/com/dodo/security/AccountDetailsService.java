package com.dodo.security;

import com.dodo.vehicle.UserAccount;
import com.dodo.vehicle.UserAccountRepository;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

/** Lets Spring Security check an email and password against the saved accounts. */
@Service
class AccountDetailsService implements UserDetailsService {

    private final UserAccountRepository users;

    AccountDetailsService(UserAccountRepository users) {
        this.users = users;
    }

    @Override
    public UserDetails loadUserByUsername(String email) {
        UserAccount user = users.findByEmail(UserAccount.normaliseEmail(email))
                .filter(account -> account.passwordHash().isPresent())
                .orElseThrow(() -> new UsernameNotFoundException("No account can sign in with that email"));
        return User.withUsername(user.id().toString())
                .password(user.passwordHash().orElseThrow())
                .roles(user.role().name())
                .build();
    }
}

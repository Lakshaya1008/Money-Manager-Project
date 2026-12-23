package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.repository.ProfileRepository;
import in.lakshayajain.moneymanager.security.AppUser;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;


@Service
@RequiredArgsConstructor
public class AppUserDetailsService implements UserDetailsService {

    private final ProfileRepository profileRepository;

    @Override
    public UserDetails loadUserByUsername(String username) throws UsernameNotFoundException {
        String normalizedEmail = username != null ? username.toLowerCase().trim() : username;

        ProfileEntity profile = profileRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UsernameNotFoundException(
                        "Profile not found with email: " + normalizedEmail));

        return new AppUser(profile);
    }
}
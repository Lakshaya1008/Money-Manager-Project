package in.bushansirgur.moneymanager.security;

import in.bushansirgur.moneymanager.entity.ProfileEntity;
import org.springframework.security.core.userdetails.User;

import java.util.List;

/** The signed-in user, carrying the profile already read for the token check so a request reads it once. */
public class AppUser extends User {

    private final transient ProfileEntity profile;

    public AppUser(ProfileEntity profile) {
        super(profile.getEmail(), profile.getPassword(), Boolean.TRUE.equals(profile.getIsActive()),
                true, true, true, List.of());
        this.profile = profile;
    }

    public ProfileEntity getProfile() {
        return profile;
    }
}

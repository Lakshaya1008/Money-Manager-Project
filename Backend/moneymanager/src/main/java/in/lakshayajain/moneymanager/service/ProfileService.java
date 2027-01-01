package in.lakshayajain.moneymanager.service;

import in.lakshayajain.moneymanager.util.EmailLayout;
import in.lakshayajain.moneymanager.util.UnsubscribeTokens;
import in.lakshayajain.moneymanager.entity.CategoryEntity;
import in.lakshayajain.moneymanager.entity.CategoryType;
import in.lakshayajain.moneymanager.repository.CategoryRepository;
import org.springframework.transaction.annotation.Transactional;
import java.util.stream.Stream;
import in.lakshayajain.moneymanager.dto.AuthDTO;
import in.lakshayajain.moneymanager.dto.ProfileDTO;
import in.lakshayajain.moneymanager.entity.ProfileEntity;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.exception.UnauthorizedException;
import in.lakshayajain.moneymanager.exception.ValidationException;
import in.lakshayajain.moneymanager.repository.ProfileRepository;
import in.lakshayajain.moneymanager.util.JwtUtil;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import in.lakshayajain.moneymanager.dto.RegisterRequest;
import in.lakshayajain.moneymanager.exception.AuthenticationException;
import in.lakshayajain.moneymanager.exception.BaseException;
import in.lakshayajain.moneymanager.security.AppUser;
import in.lakshayajain.moneymanager.security.RateLimiter;
import in.lakshayajain.moneymanager.security.RefreshTokens;
import in.lakshayajain.moneymanager.util.Hashes;
import org.springframework.http.HttpStatus;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

@Service
@RequiredArgsConstructor
@Slf4j
public class ProfileService {

    private final ProfileRepository profileRepository;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final JwtUtil jwtUtil;
    private final RateLimiter rateLimiter;
    private final CategoryRepository categoryRepository;
    private final UnsubscribeTokens unsubscribeTokens;
    private final RefreshTokens refreshTokens;
    private final AccountService accountService;

    /** What a signed-in browser is given: the answer body, and the token for its cookie. */
    public record Session(Map<String, Object> body, String refreshToken) {
    }

    private final Executor mail = Executors.newVirtualThreadPerTaskExecutor();

    private static final String DUMMY_HASH = "$2a$10$7EqJtq98hPqEX7fNZaFWoOa5gdJ9C9wYxhT6dmLY3o2dQv3qPbG6e";

    @Value("${app.activation.url}")
    private String activationURL;

    /** Answers the same whether or not the email is taken; its owner is told by email instead. */
    public void registerProfile(RegisterRequest request, String ip) {
        limitMail("register-ip:", ip);
        String email = request.email().toLowerCase().trim();
        // hashed before the lookup, so both answers take about as long
        String password = passwordEncoder.encode(request.password());
        // counted before the lookup, so a taken and a free email stop sending at the same attempt
        if (!rateLimiter.tryAcquire("signup:" + email, 3)) {
            return;
        }
        ProfileEntity existing = profileRepository.findByEmail(email).orElse(null);
        if (existing == null) {
            try {
                sendActivationLink(ProfileEntity.builder()
                        .fullName(request.fullName().trim())
                        .email(email)
                        .password(password)
                        .profileImageUrl(request.profileImageUrl())
                        // no reminder or report until the owner says which they want
                        .remindersEnabled(false)
                        .reportsEnabled(false)
                        .emailsAsked(false)
                        .build());
            } catch (DataIntegrityViolationException e) {
                // another sign-up for this address got there first: answer the same, not with a conflict
                log.info("Two sign-ups for one address arrived together");
            }
        } else if (Boolean.TRUE.equals(existing.getIsActive())) {
            sendAlreadyRegistered(existing);
        } else {
            // not proven to be anyone's yet: the newest details win, and the link still has to be opened
            existing.setFullName(request.fullName().trim());
            existing.setPassword(password);
            existing.setProfileImageUrl(request.profileImageUrl());
            sendNewActivationLink(existing);
        }
    }

    // A stranger typing an address into the forms cannot fill its inbox. Asked only when a mail would be
    // sent. Reset links are limited separately, so these forms cannot use up their allowance.
    private boolean mayMail(String email) {
        boolean allowed = rateLimiter.tryAcquireDaily("to:" + email, 5);
        if (!allowed) {
            log.warn("Daily limit of account mails to one address reached");
        }
        return allowed;
    }

    // Sent after the answer: waiting for the mail server would show which addresses have an account.
    // shortcut: a mail in flight is lost if the server stops; queue it in the database if that matters.
    private void sendLater(ProfileEntity profile, String kind, String subject, String html) {
        String to = profile.getEmail();
        Long id = profile.getId();
        mail.execute(() -> {
            try {
                emailService.sendEmail(to, subject, html);
            } catch (Exception e) {
                log.warn("Failed to send {} email to profile {}: {}", kind, id, e.getMessage());
            }
        });
    }

    private void limitMail(String kind, String ip) {
        if (!rateLimiter.tryAcquire(kind + ip, 20)) {
            throw tooManyRequests();
        }
        if (!rateLimiter.tryAcquireDaily("mail-day:" + ip, 50)) {
            throw dailyLimitReached();
        }
    }

    private void sendAlreadyRegistered(ProfileEntity profile) {
        if (!mayMail(profile.getEmail())) {
            return;
        }
        sendLater(profile, "sign-up notice", "You already have a Money Manager account",
                EmailLayout.page(activationURL, profile.getFullName(), "You already have an account",
                        EmailLayout.paragraph("Someone signed up with this email. Sign in, or use Forgot password if you need to.")
                                + EmailLayout.button("Sign in", activationURL + "/login"),
                        "If this was not you, ignore this email. Nothing changed."));
    }

    // Another request changing the row at the same moment must not show up as an error: that would hint the email exists.
    private void sendNewActivationLink(ProfileEntity profile) {
        try {
            sendActivationLink(profile);
        } catch (OptimisticLockingFailureException e) {
            log.info("Profile {} changed while a new activation link was being made", profile.getId());
        }
    }

    /** Always succeeds from the caller's point of view, so it does not reveal who has an account. */
    public void resendActivation(String email, String ip) {
        String normalizedEmail = requireEmail(email);
        limitMail("mail-ip:", ip);
        if (!rateLimiter.tryAcquire("activation:" + normalizedEmail, 3)) {
            return;
        }
        profileRepository.findByEmail(normalizedEmail)
                .filter(profile -> !Boolean.TRUE.equals(profile.getIsActive()))
                .ifPresent(this::sendNewActivationLink);
    }

    private void sendActivationLink(ProfileEntity profile) {
        boolean allowed = mayMail(profile.getEmail());
        if (!allowed && profile.getId() != null) {
            return; // changing nothing keeps the link already in the inbox working
        }
        profile.setActivationToken(UUID.randomUUID().toString());
        profile.setActivationTokenExpiry(LocalDateTime.now().plusHours(24));
        profileRepository.save(profile);
        if (!allowed) {
            return;
        }
        String link = activationURL + "/activate?token=" + profile.getActivationToken();
        sendLater(profile, "activation", "Activate your Money Manager account",
                // no name: whoever signed up chose it, and the address is not proven to be theirs yet
                EmailLayout.page(activationURL, null, "Activate your account",
                        EmailLayout.paragraph("One step left. This link works for 24 hours.")
                                + EmailLayout.button("Activate my account", link),
                        "If you did not sign up for Money Manager, ignore this email."));
    }

    public void forgotPassword(String email, String ip) {
        String normalizedEmail = requireEmail(email);
        limitMail("mail-ip:", ip);
        if (!rateLimiter.tryAcquire("reset:" + normalizedEmail, 3)) {
            return;
        }
        profileRepository.findByEmail(normalizedEmail).ifPresent(profile -> {
            // Per hour, the life of a link: once refused, the last one mailed still works, so a stranger
            // asking over and over cannot lock the owner out. Asked before that link would be replaced.
            if (!rateLimiter.tryAcquireHourly("to-reset:" + normalizedEmail, 3)) {
                log.warn("Hourly limit of reset mails to profile {} reached", profile.getId());
                return;
            }
            String token = UUID.randomUUID().toString();
            profile.setResetPasswordToken(Hashes.sha256(token));
            profile.setResetPasswordTokenExpiry(LocalDateTime.now().plusHours(1));
            try {
                profileRepository.save(profile);
            } catch (OptimisticLockingFailureException e) {
                return; // as above: answer as if nothing happened
            }
            String link = activationURL + "/reset-password?token=" + token;
            sendLater(profile, "reset", "Reset your Money Manager password",
                    EmailLayout.page(activationURL, Boolean.TRUE.equals(profile.getIsActive()) ? profile.getFullName() : null, "Reset your password",
                            EmailLayout.paragraph("This link works for 1 hour, and only the newest one works.")
                                    + EmailLayout.button("Reset my password", link),
                            "If you did not ask for this, ignore this email. Your password stays the same."));
        });
    }

    @Transactional
    public void resetPassword(String token, String newPassword) {
        if (token == null || token.trim().isEmpty()) {
            throw new ValidationException("token", "Reset token is required");
        }
        requireNewPassword(newPassword);
        ProfileEntity profile = profileRepository.findByResetPasswordToken(Hashes.sha256(token))
                .orElseThrow(() -> new ValidationException("token", "Invalid or expired reset link. Please request a new one."));
        if (profile.getResetPasswordTokenExpiry() == null ||
                LocalDateTime.now().isAfter(profile.getResetPasswordTokenExpiry())) {
            throw new ValidationException("token", "This reset link has expired. Please request a new one.");
        }
        profile.setPassword(passwordEncoder.encode(newPassword));
        profile.setTokenVersion(profile.getTokenVersion() + 1);
        profile.setResetPasswordToken(null);
        profile.setResetPasswordTokenExpiry(null);
        // The link reached this address, which is all that activation proves.
        boolean wasInactive = !Boolean.TRUE.equals(profile.getIsActive());
        profile.setIsActive(true);
        profile.setActivationToken(null);
        profile.setActivationTokenExpiry(null);
        if (wasInactive) {
            // whoever signed up chose the name and photo, and that may not have been the owner of the address
            profile.setFullName(profile.getEmail().substring(0, profile.getEmail().indexOf('@')));
            profile.setProfileImageUrl(null);
        }
        profileRepository.save(profile);
        if (wasInactive) {
            createDefaultCategories(profile);
        }
        // the owner proved who they are, so wrong guesses made by others no longer keep them out
        rateLimiter.reset("login-email:" + profile.getEmail());
        rateLimiter.resetPrefix("login:" + profile.getEmail() + "|");
    }

    public ProfileDTO updateName(String fullName) {
        if (fullName == null || fullName.trim().isEmpty()) {
            throw new ValidationException("fullName", "Full name cannot be empty");
        }
        ProfileEntity currentProfile = getCurrentProfile();
        currentProfile.setFullName(fullName.trim());
        currentProfile = profileRepository.save(currentProfile);
        return toDTO(currentProfile);
    }

    /** Signs out every other session and returns new tokens for this one. */
    public Session changePassword(String oldPassword, String newPassword) {
        if (oldPassword == null || oldPassword.trim().isEmpty()) {
            throw new ValidationException("oldPassword", "Current password is required");
        }
        requireNewPassword(newPassword);
        ProfileEntity profile = getCurrentProfile();
        if (!rateLimiter.tryAcquire("password:" + profile.getId(), 5)) {
            throw tooManyRequests();
        }
        if (!passwordEncoder.matches(oldPassword, profile.getPassword())) {
            throw new ValidationException("oldPassword", "Current password is incorrect");
        }
        rateLimiter.reset("password:" + profile.getId());
        profile.setPassword(passwordEncoder.encode(newPassword));
        profile.setTokenVersion(profile.getTokenVersion() + 1);
        // a reset link asked for earlier stops working too
        profile.setResetPasswordToken(null);
        profile.setResetPasswordTokenExpiry(null);
        profile = profileRepository.save(profile);
        return session(profile);
    }

    /** The password is asked for so that opening the link cannot activate an account somebody else set up. */
    @Transactional
    public boolean activateProfile(String activationToken, String password) {
        if (activationToken == null || activationToken.isBlank()) {
            return false;
        }
        return profileRepository.findByActivationToken(activationToken)
                .filter(profile -> profile.getActivationTokenExpiry() == null
                        || LocalDateTime.now().isBefore(profile.getActivationTokenExpiry()))
                .map(profile -> {
                    if (!rateLimiter.tryAcquire("activate:" + profile.getId(), 5)) {
                        throw tooManyRequests();
                    }
                    if (password == null || !passwordEncoder.matches(password, profile.getPassword())) {
                        throw new ValidationException("password",
                                "That password is not right. If you do not know it, use Forgot password.");
                    }
                    profile.setIsActive(true);
                    profile.setActivationToken(null);
                    profile.setActivationTokenExpiry(null);
                    profileRepository.save(profile);
                    createDefaultCategories(profile);
                    return true;
                })
                .orElse(false);
    }

    public ProfileEntity getCurrentProfile() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication.getPrincipal() instanceof AppUser user) {
            return user.getProfile();
        }
        return profileRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new UsernameNotFoundException("Profile not found with email: " + authentication.getName()));
    }

    public ProfileDTO getPublicProfile(String email) {
        ProfileEntity currentUser;
        if (email == null) {
            currentUser = getCurrentProfile();
        } else {
            currentUser = profileRepository.findByEmail(email)
                    .orElseThrow(() -> new UsernameNotFoundException("Profile not found with email: " + email));
        }
        return toDTO(currentUser);
    }

    public ProfileDTO updateProfile(ProfileDTO profileDTO) {
        ProfileEntity currentProfile = getCurrentProfile();
        if (profileDTO.getFullName() != null && !profileDTO.getFullName().trim().isEmpty()) {
            currentProfile.setFullName(profileDTO.getFullName().trim());
        }
        if (profileDTO.getProfileImageUrl() != null) {
            currentProfile.setProfileImageUrl(profileDTO.getProfileImageUrl());
        }
        if (profileDTO.getPayday() != null) {
            currentProfile.setPayday(profileDTO.getPayday() == 0 ? null : profileDTO.getPayday());
        }
        if (profileDTO.getMonthlySavingsTarget() != null) {
            currentProfile.setMonthlySavingsTarget(profileDTO.getMonthlySavingsTarget());
        }
        Boolean both = profileDTO.getEmailsEnabled();
        Boolean reminders = profileDTO.getRemindersEnabled() != null ? profileDTO.getRemindersEnabled() : both;
        Boolean reports = profileDTO.getReportsEnabled() != null ? profileDTO.getReportsEnabled() : both;
        if (reminders != null || reports != null) {
            if ((Boolean.TRUE.equals(reminders) && !currentProfile.isRemindersEnabled())
                    || (Boolean.TRUE.equals(reports) && !currentProfile.isReportsEnabled())) {
                emailService.unblock(currentProfile.getEmail()); // first: if this fails, the setting stays off
            }
            if (reminders != null) {
                currentProfile.setRemindersEnabled(reminders);
            }
            if (reports != null) {
                currentProfile.setReportsEnabled(reports);
            }
            currentProfile.setEmailsAsked(true);
        }
        currentProfile = profileRepository.save(currentProfile);
        return toDTO(currentProfile);
    }

    public void unsubscribe(String token) {
        if (unsubscribeTokens.verify(token).map(profileRepository::turnEmailsOff).orElse(0) == 0) {
            throw new ValidationException("token", "This unsubscribe link is not valid.");
        }
    }

    /** For an unsubscribe reported by Brevo. An address without an account is ignored. */
    public void turnEmailsOff(String email) {
        profileRepository.findByEmail(email.toLowerCase().trim())
                .ifPresent(profile -> profileRepository.turnEmailsOff(profile.getId()));
    }

    public Session authenticateAndGenerateToken(AuthDTO authDTO, String ip) {
        String email = requireEmail(authDTO.getEmail());
        if (authDTO.getPassword() == null || authDTO.getPassword().trim().isEmpty()) {
            throw new ValidationException("password", "Password is required");
        }
        String attemptKey = "login:" + email + "|" + ip;
        // Order matters: attempts already blocked for this address must not count against the account.
        if (!rateLimiter.tryAcquire("login-ip:" + ip, 50) || !rateLimiter.tryAcquire(attemptKey, 5)
                || !rateLimiter.tryAcquire("login-email:" + email, 20)) {
            throw tooManyRequests();
        }
        ProfileEntity profile = profileRepository.findByEmail(email).orElse(null);
        // An unknown email still costs one password check, so timing does not give it away.
        boolean matches = passwordEncoder.matches(authDTO.getPassword(),
                profile != null ? profile.getPassword() : DUMMY_HASH);
        // Not yet activated answers like a wrong password: anything else would let a stranger who just
        // signed up with an email tell whether it was free.
        if (profile == null || !matches || !Boolean.TRUE.equals(profile.getIsActive())) {
            throw new AuthenticationException("Email or password is incorrect");
        }
        rateLimiter.reset(attemptKey);
        rateLimiter.reset("login-email:" + email);
        return session(profile);
    }

    /** Swaps a refresh token for a new access token and a new refresh token. */
    @Transactional
    public Session refresh(String token) {
        // the version is compared again: a password change can land between using the token and reading the account
        ProfileEntity profile = refreshTokens.use(token)
                .flatMap(used -> profileRepository.findById(used.profileId())
                        .filter(found -> found.getTokenVersion() == used.tokenVersion()))
                .orElseThrow(() -> new AuthenticationException("Please sign in again"));
        return session(profile);
    }

    public void signOut(String token) {
        refreshTokens.forget(token);
    }

    private Session session(ProfileEntity profile) {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("token", jwtUtil.generateToken(profile.getEmail(), profile.getTokenVersion()));
        response.put("id", profile.getId());
        response.put("fullName", profile.getFullName());
        response.put("email", profile.getEmail());
        response.put("profileImageUrl", profile.getProfileImageUrl());
        response.put("remindersEnabled", profile.isRemindersEnabled());
        response.put("reportsEnabled", profile.isReportsEnabled());
        response.put("emailsAsked", profile.isEmailsAsked());
        response.put("createdAt", profile.getCreatedAt());
        response.put("updatedAt", profile.getUpdatedAt());
        return new Session(response, refreshTokens.issue(profile));
    }

    private void createDefaultCategories(ProfileEntity profile) {
        accountService.createFirst(profile);
        if (!categoryRepository.findByProfileId(profile.getId()).isEmpty()) {
            return;
        }
        record Default(CategoryType type, String name, String icon) {
        }
        categoryRepository.saveAll(Stream.of(
                        new Default(CategoryType.INCOME, "Salary", "💼"),
                        new Default(CategoryType.INCOME, "Other", "💰"),
                        new Default(CategoryType.EXPENSE, "Food", "🍔"),
                        new Default(CategoryType.EXPENSE, "Transport", "🚌"),
                        new Default(CategoryType.EXPENSE, "Bills", "🧾"),
                        new Default(CategoryType.EXPENSE, "Shopping", "🛒"),
                        new Default(CategoryType.EXPENSE, "Other", "📦"))
                .map(d -> CategoryEntity.builder().profile(profile).type(d.type()).name(d.name())
                        .icon(d.icon()).build())
                .toList());
    }

    private static String requireEmail(String email) {
        if (email == null || email.trim().isEmpty()) {
            throw new ValidationException("email", "Email is required");
        }
        String normalized = email.toLowerCase().trim();
        if (normalized.length() > 255) {
            throw new ValidationException("email", "Email is too long");
        }
        return normalized;
    }

    private static void requireNewPassword(String password) {
        if (password == null || password.length() < 6 || password.length() > 72) {
            throw new ValidationException("newPassword", "Password must be 6 to 72 characters");
        }
    }

    public static BaseException tooManyRequests() {
        return new BaseException("Too many attempts. Please wait 15 minutes and try again.",
                HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS");
    }

    public static BaseException dailyLimitReached() {
        return new BaseException("Daily email limit reached. Please try again tomorrow.",
                HttpStatus.TOO_MANY_REQUESTS, "TOO_MANY_ATTEMPTS");
    }

    public ProfileDTO toDTO(ProfileEntity profileEntity) {
        return ProfileDTO.builder()
                .id(profileEntity.getId())
                .fullName(profileEntity.getFullName())
                .email(profileEntity.getEmail())
                .profileImageUrl(profileEntity.getProfileImageUrl())
                .remindersEnabled(profileEntity.isRemindersEnabled())
                .reportsEnabled(profileEntity.isReportsEnabled())
                .emailsAsked(profileEntity.isEmailsAsked())
                .payday(profileEntity.getPayday())
                .monthlySavingsTarget(profileEntity.getMonthlySavingsTarget())
                .createdAt(profileEntity.getCreatedAt())
                .updatedAt(profileEntity.getUpdatedAt())
                .build();
    }
}
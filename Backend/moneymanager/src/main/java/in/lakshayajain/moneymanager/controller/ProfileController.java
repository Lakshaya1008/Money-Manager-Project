package in.lakshayajain.moneymanager.controller;

import in.lakshayajain.moneymanager.security.Captcha;
import in.lakshayajain.moneymanager.security.ClientIp;
import in.lakshayajain.moneymanager.security.RefreshTokens;
import in.lakshayajain.moneymanager.dto.AuthDTO;
import in.lakshayajain.moneymanager.dto.ProfileDTO;
import in.lakshayajain.moneymanager.exception.ResourceNotFoundException;
import in.lakshayajain.moneymanager.service.ProfileService;
import in.lakshayajain.moneymanager.dto.RegisterRequest;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.Map;

@RestController
@RequiredArgsConstructor
public class ProfileController {

    private static final String COOKIE = "refresh";

    private final ProfileService profileService;
    private final ClientIp clientIp;
    private final Captcha captcha;

    @PostMapping("/register")
    public ResponseEntity<Map<String, Object>> registerProfile(@Valid @RequestBody RegisterRequest request,
                                                               @RequestHeader(name = "X-Captcha-Token", required = false) String captchaToken,
                                                               HttpServletRequest http) {
        captcha.check(captchaToken, clientIp.of(http));
        profileService.registerProfile(request, clientIp.of(http));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("message", "Check your email to finish signing up.");
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @PostMapping("/activate")
    public ResponseEntity<Map<String, Object>> activateProfile(@RequestBody Map<String, String> body) {
        if (!profileService.activateProfile(body.get("token"), body.get("password"))) {
            throw new ResourceNotFoundException("Activation token not found or already used.");
        }
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("status", HttpStatus.OK.value());
        response.put("message", "Profile activated successfully. You can now login to your account.");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody AuthDTO authDTO,
                                                     @CookieValue(name = COOKIE, defaultValue = "") String old,
                                                     HttpServletRequest request) {
        ProfileService.Session session = profileService.authenticateAndGenerateToken(authDTO, clientIp.of(request));
        profileService.signOut(old); // the sign-in this browser had before is over
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), RefreshTokens.LIFE, request))
                .body(session.body());
    }

    @PostMapping("/refresh")
    public ResponseEntity<Map<String, Object>> refresh(@CookieValue(name = COOKIE, defaultValue = "") String token,
                                                       HttpServletRequest request) {
        ProfileService.Session session = profileService.refresh(token);
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), RefreshTokens.LIFE, request))
                .body(session.body());
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(@CookieValue(name = COOKIE, defaultValue = "") String token,
                                       HttpServletRequest request) {
        profileService.signOut(token);
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, cookie("", Duration.ZERO, request))
                .build();
    }

    // SameSite=Strict: only pages of this site send it, so no other site can renew or end a sign-in.
    private static String cookie(String value, Duration life, HttpServletRequest request) {
        return ResponseCookie.from(COOKIE, value).httpOnly(true).secure(true).sameSite("Strict")
                .path(request.getContextPath()).maxAge(life).build().toString();
    }

    @GetMapping("/profile")
    public ResponseEntity<ProfileDTO> getPublicProfile() {
        return ResponseEntity.ok(profileService.getPublicProfile(null));
    }

    @PutMapping("/profile")
    public ResponseEntity<ProfileDTO> updateProfile(@Valid @RequestBody ProfileDTO profileDTO) {
        return ResponseEntity.ok(profileService.updateProfile(profileDTO));
    }

    @PutMapping("/profile/update-name")
    public ResponseEntity<ProfileDTO> updateName(@RequestBody Map<String, String> body) {
        return ResponseEntity.ok(profileService.updateName(body.get("fullName")));
    }

    @PutMapping("/profile/change-password")
    public ResponseEntity<Map<String, Object>> changePassword(@RequestBody Map<String, String> body,
                                                              HttpServletRequest request) {
        ProfileService.Session session = profileService.changePassword(body.get("oldPassword"), body.get("newPassword"));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("message", "Password changed successfully");
        response.put("token", session.body().get("token"));
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie(session.refreshToken(), RefreshTokens.LIFE, request))
                .body(response);
    }

    @PostMapping("/forgot-password")
    public ResponseEntity<Map<String, Object>> forgotPassword(@RequestBody Map<String, String> body,
                                                             @RequestHeader(name = "X-Captcha-Token", required = false) String captchaToken,
                                                             HttpServletRequest request) {
        captcha.check(captchaToken, clientIp.of(request));
        profileService.forgotPassword(body.get("email"), clientIp.of(request));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("message", "If an account with that email exists, a reset link has been sent.");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/resend-activation")
    public ResponseEntity<Map<String, Object>> resendActivation(@RequestBody Map<String, String> body,
                                                                @RequestHeader(name = "X-Captcha-Token", required = false) String captchaToken,
                                                                HttpServletRequest request) {
        captcha.check(captchaToken, clientIp.of(request));
        profileService.resendActivation(body.get("email"), clientIp.of(request));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("message", "If that account is waiting for activation, a new link has been sent.");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/unsubscribe")
    public ResponseEntity<Map<String, Object>> unsubscribe(@RequestBody Map<String, String> body) {
        profileService.unsubscribe(body.get("token"));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("message", "You will not get reminder or report emails any more.");
        return ResponseEntity.ok(response);
    }

    @PostMapping("/reset-password")
    public ResponseEntity<Map<String, Object>> resetPassword(@RequestBody Map<String, String> body) {
        profileService.resetPassword(body.get("token"), body.get("newPassword"));
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("timestamp", LocalDateTime.now().toString());
        response.put("message", "Password reset successfully. You can now login with your new password.");
        return ResponseEntity.ok(response);
    }
}
package in.bushansirgur.moneymanager.service;

import in.bushansirgur.moneymanager.dto.ProfileDTO;
import in.bushansirgur.moneymanager.entity.ProfileEntity;
import in.bushansirgur.moneymanager.repository.ProfileRepository;
import in.bushansirgur.moneymanager.util.JwtUtil;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class ProfileServiceTest {

    // A caller-supplied id would make save() overwrite that user's account.
    @Test
    void registerProfile_ignoresIdAndTimestampsSentByCaller() {
        ProfileRepository repository = mock(ProfileRepository.class);
        ProfileService service = new ProfileService(repository, mock(EmailService.class),
                mock(PasswordEncoder.class), mock(AuthenticationManager.class), mock(JwtUtil.class));
        when(repository.save(any(ProfileEntity.class))).thenAnswer(call -> call.getArgument(0));

        service.registerProfile(ProfileDTO.builder()
                .id(1L)
                .fullName("Someone Else")
                .email("someone.else@example.com")
                .password("secret123")
                .createdAt(LocalDateTime.of(2000, 1, 1, 0, 0))
                .updatedAt(LocalDateTime.of(2000, 1, 1, 0, 0))
                .build());

        ArgumentCaptor<ProfileEntity> saved = ArgumentCaptor.forClass(ProfileEntity.class);
        verify(repository).save(saved.capture());
        assertNull(saved.getValue().getId());
        assertNull(saved.getValue().getCreatedAt());
        assertNull(saved.getValue().getUpdatedAt());
    }
}

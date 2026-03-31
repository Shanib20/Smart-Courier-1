package com.smartcourier.auth.service;

import com.smartcourier.auth.dto.LoginRequest;
import com.smartcourier.auth.dto.SignupRequest;
import com.smartcourier.auth.entity.Role;
import com.smartcourier.auth.entity.UserAccount;
import com.smartcourier.auth.repository.UserAccountRepository;
import com.smartcourier.auth.security.JwtService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.time.Instant;
import java.util.Optional;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserAccountRepository userAccountRepository;
    @Mock
    private PasswordEncoder passwordEncoder;
    @Mock
    private AuthenticationManager authenticationManager;
    @Mock
    private JwtService jwtService;
    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private AuthService authService;

    @Test
    void signupShouldCreateCustomerByDefault() {
        SignupRequest request = new SignupRequest("Asha Patel", "asha@example.com", "password123", "9999999999", null);
        UserAccount saved = new UserAccount();
        saved.setId(10L);
        saved.setFullName(request.fullName());
        saved.setEmail(request.email());
        saved.setRoles(Set.of(Role.ROLE_CUSTOMER));
        saved.setCreatedAt(Instant.now());

        when(userAccountRepository.existsByEmail(request.email())).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("encoded");
        when(userAccountRepository.save(any(UserAccount.class))).thenReturn(saved);
        when(jwtService.generateToken(saved.getEmail(), saved.getId(), Set.of("ROLE_CUSTOMER"))).thenReturn("token");
        when(jwtService.extractExpiration("token")).thenReturn(Instant.now().plusSeconds(3600));

        var response = authService.signup(request);

        assertThat(response.email()).isEqualTo("asha@example.com");
        assertThat(response.roles()).containsExactly("ROLE_CUSTOMER");
        assertThat(response.token()).isEqualTo("token");
    }

    @Test
    void signupShouldRejectDuplicateEmail() {
        SignupRequest request = new SignupRequest("Asha Patel", "asha@example.com", "password123", "9999999999", null);
        when(userAccountRepository.existsByEmail(request.email())).thenReturn(true);

        assertThatThrownBy(() -> authService.signup(request))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Email is already registered");
    }

    @Test
    void signupShouldUseRequestedAdminRole() {
        SignupRequest request = new SignupRequest("Admin User", "admin@example.com", "password123", "9999999999", Set.of("ADMIN"));
        UserAccount saved = new UserAccount();
        saved.setId(20L);
        saved.setFullName(request.fullName());
        saved.setEmail(request.email());
        saved.setRoles(Set.of(Role.ROLE_ADMIN));
        saved.setCreatedAt(Instant.now());

        when(userAccountRepository.existsByEmail(request.email())).thenReturn(false);
        when(passwordEncoder.encode(request.password())).thenReturn("encoded");
        when(userAccountRepository.save(any(UserAccount.class))).thenReturn(saved);
        when(jwtService.generateToken(saved.getEmail(), saved.getId(), Set.of("ROLE_ADMIN"))).thenReturn("admin-token");
        when(jwtService.extractExpiration("admin-token")).thenReturn(Instant.now().plusSeconds(3600));

        var response = authService.signup(request);

        assertThat(response.roles()).containsExactly("ROLE_ADMIN");
        verify(rabbitTemplate).convertAndSend("smartcourier.user.audit", "USER_REGISTERED:admin@example.com");
    }

    @Test
    void loginShouldAuthenticateAndReturnToken() {
        LoginRequest request = new LoginRequest("asha@example.com", "password123");
        UserAccount user = new UserAccount();
        user.setId(10L);
        user.setFullName("Asha Patel");
        user.setEmail("asha@example.com");
        user.setRoles(Set.of(Role.ROLE_CUSTOMER));

        when(userAccountRepository.findByEmail(request.email())).thenReturn(Optional.of(user));
        when(jwtService.generateToken(user.getEmail(), user.getId(), Set.of("ROLE_CUSTOMER"))).thenReturn("token");
        when(jwtService.extractExpiration("token")).thenReturn(Instant.now().plusSeconds(3600));

        var response = authService.login(request);

        verify(authenticationManager).authenticate(new UsernamePasswordAuthenticationToken("asha@example.com", "password123"));
        assertThat(response.token()).isEqualTo("token");
        assertThat(response.email()).isEqualTo("asha@example.com");
    }

    @Test
    void getUsersShouldReturnMappedSummaries() {
        UserAccount user = new UserAccount();
        user.setId(10L);
        user.setFullName("Asha Patel");
        user.setEmail("asha@example.com");
        user.setPhoneNumber("9999999999");
        user.setRoles(Set.of(Role.ROLE_CUSTOMER));
        user.setCreatedAt(Instant.now());
        when(userAccountRepository.findAll()).thenReturn(List.of(user));

        var users = authService.getUsers();

        assertThat(users).hasSize(1);
        assertThat(users.get(0).email()).isEqualTo("asha@example.com");
    }

    @Test
    void getUserShouldReturnMappedSummary() {
        UserAccount user = new UserAccount();
        user.setId(10L);
        user.setFullName("Asha Patel");
        user.setEmail("asha@example.com");
        user.setPhoneNumber("9999999999");
        user.setRoles(Set.of(Role.ROLE_CUSTOMER));
        user.setCreatedAt(Instant.now());
        when(userAccountRepository.findById(10L)).thenReturn(Optional.of(user));

        var summary = authService.getUser(10L);

        assertThat(summary.id()).isEqualTo(10L);
        assertThat(summary.fullName()).isEqualTo("Asha Patel");
    }

    @Test
    void getUserShouldThrowWhenMissing() {
        when(userAccountRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.getUser(99L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("User not found");
    }
}

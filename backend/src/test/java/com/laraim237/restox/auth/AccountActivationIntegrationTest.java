package com.laraim237.restox.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;

import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.laraim237.restox.auth.dto.AuthDtos.RegisterRequest;
import com.laraim237.restox.common.exception.InvalidTokenException;
import com.laraim237.restox.user.User;
import com.laraim237.restox.user.UserRepository;

@SpringBootTest
@Testcontainers
public class AccountActivationIntegrationTest {
	
	@Container
	@ServiceConnection
	static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");
	
	@Autowired AuthService authService;
	@Autowired UserRepository userRepository;

	@MockitoBean MailService mailService;
	
	private String newEmail() {
        return "user-" + UUID.randomUUID() + "@test.com";
    }
	
	private RegisterRequest registration(String email) {
		return new RegisterRequest("Test User", email, "Password-12345");
	}
	
	private String sentCode() {
		ArgumentCaptor<String> code = ArgumentCaptor.forClass(String.class);
		verify(mailService).sendEmailConfirmation(any(User.class), code.capture());
		return code.getValue();
	}
	
	@Test
	public void register_thenActivate_withTheEmailedCode() {
		String email = newEmail();
		
		authService.register(registration(email));
		assertThat(userRepository.findByEmailIgnoreCase(email).orElseThrow().isActive()).isFalse();
		
		authService.activate(email, sentCode());
		assertThat(userRepository.findByEmailIgnoreCase(email).orElseThrow().isActive()).isTrue();
		}
	
	@Test
	void activate_isRefusedAfterFiveWrongCodes_evenWithTheRightOne() {
		String email = newEmail();
		authService.register(registration(email));
		String realCode = sentCode();
		String wrongCode = realCode.equals("000000") ? "000000" : "111111";
		
		for(int i=0; i<5; i++) {
			assertThatThrownBy(()-> authService.activate(email, wrongCode))
			.isInstanceOf(InvalidTokenException.class);
		}
		
		assertThatThrownBy(()-> authService.activate(email, realCode))
		.isInstanceOf(InvalidTokenException.class);
		
		assertThat(userRepository.findByEmailIgnoreCase(email).orElseThrow().isActive()).isFalse();
	}

}

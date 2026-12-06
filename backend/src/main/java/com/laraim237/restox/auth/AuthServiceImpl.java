package com.laraim237.restox.auth;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.laraim237.restox.audit.AuditAction;
import com.laraim237.restox.audit.AuditService;
import com.laraim237.restox.auth.dto.AuthDtos.AuthResponse;
import com.laraim237.restox.auth.dto.AuthDtos.LoginRequest;
import com.laraim237.restox.auth.dto.AuthDtos.RegisterRequest;
import com.laraim237.restox.auth.dto.AuthDtos.Rotation;
import com.laraim237.restox.common.exception.InvalidTokenException;
import com.laraim237.restox.user.User;
import com.laraim237.restox.user.UserRepository;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/*
 * @author Larissa Nkouego
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AuthServiceImpl implements AuthService {

	private static final String MSG_INVALID_REFRESH_TOKEN = "Invalid refresh token";
	
	private final UserRepository userRepository;
	private final TokenRepository tokenRepository;
	
	private final PasswordEncoder passwordEncoder;
	private final AuthenticationManager authenticationManager;
	
	private final JwtService jwtService;
	private final MailService mailService;
	private final AuditService auditService;
	private final LoginAttemptService loginAttemptService;
	private final RefreshTokenService refreshTokenService;
	private final OneTimeTokenService oneTimeTokenService;

	@Override
	public AuthResponse login(LoginRequest request) {
		Authentication authentication;

		try {
			authentication = authenticationManager
					.authenticate(new UsernamePasswordAuthenticationToken(request.email(), request.password()));
		} catch (BadCredentialsException ex) {
			loginAttemptService.recordFailure(request.email());
			throw ex;
		}

		UserDetailsImpl principal = (UserDetailsImpl) authentication.getPrincipal();
		loginAttemptService.recordSuccess(principal.getUser().getId());

		
		auditService.record(AuditAction.LOGIN_SUCCESS, principal.getUser().getId());
		
		String refreshToken = refreshTokenService.issue(principal.getUser());

		return buildAuthResponse(principal, refreshToken);
	}

	@Override
	public AuthResponse refresh(String refreshToken) {
		
		if(refreshToken == null || refreshToken.isBlank()) {
			throw new BadCredentialsException(MSG_INVALID_REFRESH_TOKEN);
		}
		
		Rotation rotation = refreshTokenService.rotate(refreshToken);
		
		UserDetailsImpl principal = new UserDetailsImpl(rotation.user());
		
		return buildAuthResponse(principal, rotation.refreshToken());
	}

	@Override
	public void logout(String refreshToken) {
		if (refreshToken != null && !refreshToken.isBlank()) {
			refreshTokenService.revoke(refreshToken);
		}
	}

	@Override
	@Transactional(noRollbackFor = InvalidTokenException.class)
	public void activate(String email, String code) {
		User user = oneTimeTokenService.consumeCode(email, code);
		user.setActive(true);
		auditService.record(AuditAction.ACCOUNT_ACTIVATED, user.getId());
	}
	
	@Override
	public void forgotPassword(String email) {
		userRepository.findByEmailWithRestaurant(email.trim())
		.filter(user -> new UserDetailsImpl(user).isEnabled())
		.ifPresent(user -> {
			String rawToken = oneTimeTokenService.issue(user, TokenType.PASSWORD_RESET);
			try {
                mailService.sendPasswordReset(user, rawToken);
            } catch (RuntimeException e) {
                log.warn("Could not send password reset email, userId={}", user.getId());
            }
		});
	}
	
	@Override
	@Transactional
	public void setPassword(String rawToken, String newPassword) {
		User user = oneTimeTokenService.consume(rawToken, TokenType.PASSWORD_RESET);

		user.setPasswordHash(passwordEncoder.encode(newPassword));
		
		tokenRepository.revokeAllRefreshTokens(user.getId(), TokenType.REFRESH);
		
		loginAttemptService.recordSuccess(user.getId());

		auditService.record(AuditAction.PASSWORD_CHANGED, user.getId());
	}
	
	@Override
	public void register(RegisterRequest request) {
		String email = request.email().trim();
		if (userRepository.existsByEmailIgnoreCase(email)) {
			return;
		}

		User user;
		try {
			user = userRepository.save(User.builder()
					.fullName(request.fullName())
					.email(email)
					.passwordHash(passwordEncoder.encode(request.password()))
					.platformAdmin(false)
					.active(false)
					.build());
		} catch (DataIntegrityViolationException e) {
			return; 
		}

		sendConfirmationCode(user);
	}
	
	@Override
	public void resendConfirmation(String email) {
		userRepository.findByEmailIgnoreCase(email.trim())
				.filter(user -> !user.isActive())
				.ifPresent(this::sendConfirmationCode);
	}
	
	private void sendConfirmationCode(User user) {
		String code = oneTimeTokenService.issueCode(user);
		try {
			mailService.sendEmailConfirmation(user, code);
		} catch (RuntimeException e) {
			log.warn("Could not send confirmation email, userId={}", user.getId());
		}
	}
	
	private AuthResponse buildAuthResponse(UserDetailsImpl principal, String refreshToken) {
		return AuthResponse.builder()
				.accessToken(jwtService.generateAccessToken(principal))
				.tokenType("Bearer")
				.expiresIn(jwtService.getAccessTokenTtl().toSeconds())
				.refreshToken(refreshToken)
				.build();
	}
}

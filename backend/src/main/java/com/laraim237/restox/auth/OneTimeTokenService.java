package com.laraim237.restox.auth;

import java.time.Duration;
import java.time.Instant;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.laraim237.restox.common.exception.InvalidTokenException;
import com.laraim237.restox.user.User;
import com.laraim237.restox.user.UserRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class OneTimeTokenService {
	@Value("${app.security.activation-token.ttl}") private Duration activationTtl;
	@Value("${app.security.password-reset-token.ttl}") private Duration passwordResetTtl;
	@Value("${app.security.otp.ttl}") private Duration otpTtl;
	@Value("${app.security.otp.max-attempts}") private int otpMaxAttempts;
	
	private final TokenRepository tokenRepository;
	private final UserRepository userRepository;
	
	@Transactional
	public String issue(User user, TokenType type) {
		tokenRepository.invalidateUnused(user.getId(), type);
		
		String rawToken = TokenUtils.generate();
		
		tokenRepository.save(Token.builder()
				.user(user)
				.type(type)
				.tokenHash(TokenUtils.sha256Hex(rawToken))
				.expiresAt(Instant.now().plus(ttlFor(type)))
				.build());
		
		return rawToken;
	}
	
	@Transactional
	public User consume(String rawToken, TokenType tokenType) {
		if (tokenType == TokenType.REFRESH) {
			throw new IllegalArgumentException("Refresh tokens are rotated, not consumed");
		}

		Token token = tokenRepository.findByTokenHash(TokenUtils.sha256Hex(rawToken))
				.orElseThrow(OneTimeTokenService::invalid);

		if (token.getType() != tokenType
				|| token.isRevoked()
				|| token.getExpiresAt().isBefore(Instant.now())
				|| tokenRepository.markAsUsed(token.getId()) == 0
			) {
			throw invalid();
		}
		return token.getUser();
	}
	
	@Transactional
	public String issueCode(User user) {
		tokenRepository.invalidateUnused(user.getId(), TokenType.ACTIVATION);
		
		String code = TokenUtils.generateCode();
		
		tokenRepository.save(
				Token.builder()
				.user(user)
				.type(TokenType.ACTIVATION)
				.tokenHash(hashCode(user, code))
				.expiresAt(Instant.now().plus(otpTtl))
				.build());
		
		return code;
	}
	
	@Transactional(noRollbackFor = InvalidTokenException.class)
	public User consumeCode(String email, String code) {
		User user = userRepository.findByEmailIgnoreCase(email.trim())
				.orElseThrow(OneTimeTokenService::invalid);

		Token token = tokenRepository.findPending(user.getId(), TokenType.ACTIVATION)
				.orElseThrow(OneTimeTokenService::invalid);

		boolean attemptAllowed = tokenRepository.registerAttempt(token.getId(), otpMaxAttempts) == 1;
		boolean codeMatches = token.getTokenHash().equals(hashCode(user, code));

		if (token.getExpiresAt().isBefore(Instant.now())
				|| !attemptAllowed
				|| !codeMatches
				|| tokenRepository.markAsUsed(token.getId()) == 0) {
			throw invalid();
		}
		return user;
	}

	private static InvalidTokenException invalid() {
		return new InvalidTokenException("INVALID_OR_EXPIRED_TOKEN", "Invalid or expired token");
	}
	private String hashCode(User user, String code) {
		return TokenUtils.sha256Hex(user.getId() + ":" + code);
	}
	
	private Duration ttlFor(TokenType type) {
		return switch (type) {
			case ACTIVATION -> activationTtl;
			case PASSWORD_RESET -> passwordResetTtl;
			case REFRESH -> throw new IllegalArgumentException("Refresh tokens are issued by RefreshTokenService");
		};
	}	

}

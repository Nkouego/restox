package com.laraim237.restox.auth;

import com.laraim237.restox.auth.dto.AuthDtos.AuthResponse;
import com.laraim237.restox.auth.dto.AuthDtos.LoginRequest;
import com.laraim237.restox.auth.dto.AuthDtos.RegisterRequest;

public interface AuthService {
	
	AuthResponse login(LoginRequest request);
	
	AuthResponse refresh(String refreshToken);

	void logout(String refreshToken);

	void activate(String email, String code);

	void forgotPassword(String email);

	void setPassword(String rawToken, String newPassword);

	void register(RegisterRequest request);

	void resendConfirmation(String email);

}

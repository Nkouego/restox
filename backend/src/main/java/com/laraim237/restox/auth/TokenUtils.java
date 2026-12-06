package com.laraim237.restox.auth;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Base64;
import java.util.HexFormat;

public class TokenUtils {
	
	private static final SecureRandom RANDOM = new SecureRandom();

	public static String generate() {
		byte[] bytes = new byte[32];
		RANDOM.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}
	
	public static String sha256Hex(String value) {
		try {
			MessageDigest digest = MessageDigest.getInstance("sha-256");
			return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
		} catch (NoSuchAlgorithmException e) {
			throw new IllegalStateException(e);
		}
	}
	
	public static String generateCode() {
		return String.format("%06d", RANDOM.nextInt(1_000_000));
	}

}

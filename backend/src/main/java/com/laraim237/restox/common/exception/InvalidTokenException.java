package com.laraim237.restox.common.exception;

public class InvalidTokenException extends RuntimeException{

	private final String code;

	public InvalidTokenException(String code, String message) {
		super(message);
		this.code = code;
	}

	public String getCode() {
		return code;
	}
	
}	

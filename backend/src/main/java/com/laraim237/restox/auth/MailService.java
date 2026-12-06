package com.laraim237.restox.auth;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import com.laraim237.restox.user.User;

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class MailService {
	
	private final JavaMailSender mailSender;
	private final TemplateEngine templateEngine;
	
	@Value("${app.mail.from}") private String from;
	@Value("${app.frontend.base-url}") private String baseUrl;
	@Value("${app.security.password-reset-token.ttl}") private Duration passwordResetTtl;
	@Value("${app.security.otp.ttl}") private Duration otpTtl;

	
	public void sendEmailConfirmation(User user, String code) {
		Context context = new Context();
		
		context.setVariable("fullName", user.getFullName());
		context.setVariable("code", code);
		context.setVariable("validity", describe(otpTtl));
		
		send(user, "Confirmez votre adresse email", "mail/email-confirmation", context);
	}

	public void sendPasswordReset(User user, String rawToken) {
		Context context = new Context();
		
		context.setVariable("fullName", user.getFullName());
		context.setVariable("link", baseUrl + "/reset-password?token=" + rawToken);
		context.setVariable("validity", describe(passwordResetTtl));
		
		send(user, "Réinitialisation de votre mot de passe", "mail/password-reset", context );
	}
	

	private void send(User user, String subject, String template, Context context) {
		
		String html = templateEngine.process(template, context);

		try {
			MimeMessage message = mailSender.createMimeMessage();
			MimeMessageHelper helper = new MimeMessageHelper(message, "UTF-8");
			helper.setFrom(from);
			helper.setTo(user.getEmail());
			helper.setSubject(subject);
			helper.setText(html, true);
			mailSender.send(message);
		} catch (MessagingException e) {
			throw new IllegalStateException("Could not build email", e);
		}
	}
	
	static String describe(Duration duration) {
		long minutes = duration.toMinutes();

		if (minutes >= 1440 && minutes % 1440 == 0) {
			long days = minutes / 1440;
			return days + (days > 1 ? " jours" : " jour");
		}
		if (minutes >= 60 && minutes % 60 == 0) {
			long hours = minutes / 60;
			return hours + (hours > 1 ? " heures" : " heure");
		}
		return minutes + (minutes > 1 ? " minutes" : " minute");
	}
}

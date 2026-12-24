package com.dellivery.ndrrescue.customerchat.service;

import com.dellivery.ndrrescue.conversation.entity.ConversationEntity;
import com.dellivery.ndrrescue.customerchat.entity.CustomerChatLinkEntity;
import com.dellivery.ndrrescue.customerchat.repository.CustomerChatLinkRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CustomerChatLinkService {

    private static final Duration LINK_LIFETIME = Duration.ofDays(7);
    private static final Pattern TOKEN_FORMAT = Pattern.compile("[A-Za-z0-9_-]{43}");
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final CustomerChatLinkRepository linkRepository;
    private final String frontendBaseUrl;

    public CustomerChatLinkService(
            CustomerChatLinkRepository linkRepository,
            @Value("${customer-chat.frontend-base-url:http://localhost:3000}")
            String frontendBaseUrl
    ) {
        this.linkRepository = linkRepository;
        this.frontendBaseUrl = trimTrailingSlashes(frontendBaseUrl);
    }

    @Transactional
    public Optional<CreatedCustomerChatLink> createIfMissing(
            ConversationEntity conversation
    ) {
        if (conversation.getId() == null) {
            throw new IllegalArgumentException("Conversation must be persisted before link creation");
        }
        if (linkRepository.findByConversation_Id(conversation.getId()).isPresent()) {
            return Optional.empty();
        }

        byte[] tokenBytes = new byte[32];
        SECURE_RANDOM.nextBytes(tokenBytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(tokenBytes);

        CustomerChatLinkEntity link = new CustomerChatLinkEntity();
        link.setConversation(conversation);
        link.setTokenHash(hashToken(token));
        link.setExpiresAt(Instant.now().plus(LINK_LIFETIME));
        link.setRevoked(false);
        link = linkRepository.save(link);

        return Optional.of(new CreatedCustomerChatLink(
                link,
                token,
                frontendBaseUrl + "/chat/" + token
        ));
    }

    @Transactional(readOnly = true)
    public CustomerChatLinkEntity requireValidToken(String token) {
        if (token == null || !TOKEN_FORMAT.matcher(token).matches()) {
            throw invalidLink();
        }
        CustomerChatLinkEntity link = linkRepository.findByTokenHash(hashToken(token))
                .orElseThrow(this::invalidLink);
        if (link.isRevoked() || !link.getExpiresAt().isAfter(Instant.now())) {
            throw new ResponseStatusException(
                    HttpStatus.GONE,
                    "This customer chat link has expired or was revoked"
            );
        }
        return link;
    }

    public static String hashToken(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(token.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }

    private ResponseStatusException invalidLink() {
        return new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Customer chat link was not found"
        );
    }

    private static String trimTrailingSlashes(String baseUrl) {
        String normalized = baseUrl == null ? "" : baseUrl.trim();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (!normalized.startsWith("http://") && !normalized.startsWith("https://")) {
            throw new IllegalStateException(
                    "Customer chat frontend base URL must use HTTP or HTTPS"
            );
        }
        return normalized;
    }

    public record CreatedCustomerChatLink(
            CustomerChatLinkEntity entity,
            String token,
            String chatUrl
    ) {
    }
}

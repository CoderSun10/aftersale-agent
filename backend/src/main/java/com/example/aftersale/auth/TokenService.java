package com.example.aftersale.auth;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

@Service
public class TokenService {
    private final ObjectMapper objectMapper;
    private final String secret;
    private final long tokenHours;

    public TokenService(ObjectMapper objectMapper,
                        @Value("${app.auth-secret}") String secret,
                        @Value("${app.token-hours}") long tokenHours) {
        this.objectMapper = objectMapper;
        this.secret = secret;
        this.tokenHours = tokenHours;
    }

    public String createToken(Long userId) {
        try {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("uid", userId);
            payload.put("exp", Instant.now().plusSeconds(tokenHours * 3600).getEpochSecond());
            String payloadPart = base64Url(objectMapper.writeValueAsBytes(payload));
            return payloadPart + "." + sign(payloadPart);
        } catch (Exception ex) {
            throw new IllegalStateException("令牌生成失败", ex);
        }
    }

    public Optional<Long> parseUserId(String token) {
        try {
            String[] parts = token.split("\\.");
            if (parts.length != 2) {
                return Optional.empty();
            }
            byte[] expected = Base64.getUrlDecoder().decode(parts[1]);
            byte[] actual = Base64.getUrlDecoder().decode(sign(parts[0]));
            if (!MessageDigest.isEqual(expected, actual)) {
                return Optional.empty();
            }
            JsonNode node = objectMapper.readTree(Base64.getUrlDecoder().decode(parts[0]));
            long exp = node.path("exp").asLong(0);
            if (exp < Instant.now().getEpochSecond()) {
                return Optional.empty();
            }
            long uid = node.path("uid").asLong(0);
            return uid > 0 ? Optional.of(uid) : Optional.empty();
        } catch (Exception ex) {
            return Optional.empty();
        }
    }

    private String sign(String payloadPart) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return base64Url(mac.doFinal(payloadPart.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException("令牌签名失败", ex);
        }
    }

    private String base64Url(byte[] bytes) {
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}

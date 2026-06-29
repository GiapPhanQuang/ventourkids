package com.ventourkids.security.jwt;

import io.jsonwebtoken.JwtException;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.http.ResponseEntity;
import java.util.Map;

@Component
public class GoogleTokenProvider {
    private final RestTemplate restTemplate;

    public GoogleTokenProvider() {
        this.restTemplate = new RestTemplate();
    }

    public Map<String, Object> verifyAndGetPayload(String token) {
        try {
            ResponseEntity<Map> response = restTemplate.getForEntity(
                "https://www.googleapis.com/oauth2/v3/userinfo?access_token=" + token,
                Map.class
            );
            
            Map<String, Object> body = response.getBody();
            if (body == null || !body.containsKey("email")) {
                throw new JwtException("Invalid Google token: No email found");
            }
            
            return body;
        } catch (Exception e) {
            throw new JwtException("Failed to verify Google token against Google API", e);
        }
    }
}

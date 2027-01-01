package in.lakshayajain.moneymanager.util;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Component;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Base64;
import java.util.Date;
import java.util.HexFormat;
import java.util.Set;
import java.util.function.Function;

@Component
public class JwtUtil {

    @Value("${jwt.secret}")
    private String secret;

    /** Short, because a stolen access token cannot be taken back; the refresh cookie renews it. */
    @Value("${jwt.expiration.minutes:15}")
    private int expirationMinutes;

    /** SHA-256 of the example secrets once published in this repository: anyone can sign tokens with them. */
    private static final Set<String> PUBLISHED_SECRETS = Set.of(
            "159e3907ede0fadfd5c219fbe2159cae90dbf7c675107e28495e4430be526e02",
            "172f8460714b1e34292c0be80db4825e725bc99a72ef1925658c70278b0ad611",
            "38b78153e72950cb53a21864f7ff84bdde3cbc8d147f3ecafddd8be3ca2a32ec",
            "ca71151d7535080af44a78e92672a43e7b50c1600ddddda88766188222a78791",
            "5ea034ad6636dda4069080a6abac427cc1dc2f3f26b81a8c014456f4c4167550",
            "21567762980f2cdd25cca149a9f4bb92cd879a9d3d38e37805fef0e47ced8b29");

    @PostConstruct
    void refusePublishedSecrets() throws NoSuchAlgorithmException {
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8));
        if (PUBLISHED_SECRETS.contains(HexFormat.of().formatHex(hash))) {
            throw new IllegalStateException("JWT_SECRET is a published example. Generate one: openssl rand -base64 32");
        }
        getSigningKey(); // an empty or short secret stops startup here, not at the first sign-in
    }

    private SecretKey getSigningKey() {
        byte[] keyBytes = null;
        try {
            keyBytes = Base64.getDecoder().decode(secret);
        } catch (IllegalArgumentException e) {
            // not Base64
        }
        // A plain 32 character secret also decodes as Base64, into 24 bytes, which is too short for HS256.
        if (keyBytes == null || keyBytes.length < 32) {
            keyBytes = secret.getBytes(StandardCharsets.UTF_8);
        }
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public String extractUsername(String token) {
        return extractClaim(token, Claims::getSubject);
    }

    public Date extractExpiration(String token) {
        return extractClaim(token, Claims::getExpiration);
    }

    public <T> T extractClaim(String token, Function<Claims, T> claimsResolver) {
        final Claims claims = extractAllClaims(token);
        return claimsResolver.apply(claims);
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private Boolean isTokenExpired(String token) {
        return extractExpiration(token).before(new Date());
    }

    public Boolean validateToken(String token, UserDetails userDetails) {
        final String username = extractUsername(token);
        return (username.equals(userDetails.getUsername()) && !isTokenExpired(token));
    }

    public Integer extractVersion(String token) {
        return extractClaim(token, claims -> claims.get("ver", Integer.class));
    }

    public String generateToken(String email, int version) {
        long expirationMillis = (long) expirationMinutes * 60 * 1000;
        return Jwts.builder()
                .subject(email)
                .claim("ver", version)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMillis))
                .signWith(getSigningKey(), Jwts.SIG.HS256)
                .compact();
    }
}

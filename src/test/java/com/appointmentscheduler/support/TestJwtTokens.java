package com.appointmentscheduler.support;

import com.appointmentscheduler.config.OAuthSecuritySupport;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;

/** Signed JWTs for integration tests (matches {@link TestJwtConfig} HS256 secret). */
public final class TestJwtTokens {

    static final String TEST_SECRET = "integration-test-secret-key-32b!!";

    private TestJwtTokens() {}

    public static String validBearerWithCustomerId(UUID customerId) throws Exception {
        return signCustomerToken(customerId, List.of(OAuthSecuritySupport.BOOKING_SCOPE), OAuthSecuritySupport.RESOURCE_AUDIENCE);
    }

    public static String validBearerWithCustomerIdMissingBookingScope(UUID customerId) throws Exception {
        return signCustomerToken(customerId, List.of(), OAuthSecuritySupport.RESOURCE_AUDIENCE);
    }

    public static String validBearerWithCustomerIdWrongAudience(UUID customerId) throws Exception {
        return signCustomerToken(customerId, List.of(OAuthSecuritySupport.BOOKING_SCOPE), "other-audience");
    }

    public static String validManagerBearer(UUID managerDealershipId) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .subject("integration-test-manager")
                        .claim(OAuthSecuritySupport.MANAGER_DEALERSHIP_CLAIM, managerDealershipId.toString())
                        .audience(OAuthSecuritySupport.RESOURCE_AUDIENCE)
                        .claim("scope", OAuthSecuritySupport.ADMIN_SCOPE)
                        .expirationTime(Date.from(now.plusSeconds(3600)))
                        .issueTime(Date.from(now))
                        .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(TEST_SECRET.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    private static String signCustomerToken(UUID customerId, List<String> scopes, String audience) throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet.Builder builder =
                new JWTClaimsSet.Builder()
                        .subject("integration-test")
                        .claim("customer_id", customerId.toString())
                        .audience(audience)
                        .expirationTime(Date.from(now.plusSeconds(3600)))
                        .issueTime(Date.from(now));
        if (!scopes.isEmpty()) {
            builder.claim("scope", String.join(" ", scopes));
        }
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), builder.build());
        jwt.sign(new MACSigner(TEST_SECRET.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    public static String validBearerWithMalformedCustomerIdClaim() throws Exception {
        Instant now = Instant.now();
        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .subject("integration-test")
                        .claim("customer_id", "not-a-valid-uuid")
                        .audience(OAuthSecuritySupport.RESOURCE_AUDIENCE)
                        .claim("scope", OAuthSecuritySupport.BOOKING_SCOPE)
                        .expirationTime(Date.from(now.plusSeconds(3600)))
                        .issueTime(Date.from(now))
                        .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(TEST_SECRET.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }

    public static String expiredBearerToken() throws Exception {
        Instant expiredAt = Instant.now().minusSeconds(120);
        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .subject("demo")
                        .claim("customer_id", DemoIds.CUSTOMER.toString())
                        .audience(OAuthSecuritySupport.RESOURCE_AUDIENCE)
                        .expirationTime(Date.from(expiredAt))
                        .issueTime(Date.from(expiredAt.minusSeconds(3600)))
                        .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(TEST_SECRET.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }
}
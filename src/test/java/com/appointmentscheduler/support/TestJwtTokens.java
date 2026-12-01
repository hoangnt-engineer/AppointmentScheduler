package com.appointmentscheduler.support;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.MACSigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;

/** Signed JWTs for integration tests (matches {@link TestJwtConfig} HS256 secret). */
public final class TestJwtTokens {

    static final String TEST_SECRET = "integration-test-secret-key-32b!!";

    private TestJwtTokens() {}

    public static String expiredBearerToken() throws Exception {
        Instant expiredAt = Instant.now().minusSeconds(120);
        JWTClaimsSet claims =
                new JWTClaimsSet.Builder()
                        .subject("demo")
                        .claim("customer_id", DemoIds.CUSTOMER.toString())
                        .expirationTime(Date.from(expiredAt))
                        .issueTime(Date.from(expiredAt.minusSeconds(3600)))
                        .build();
        SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.HS256), claims);
        jwt.sign(new MACSigner(TEST_SECRET.getBytes(StandardCharsets.UTF_8)));
        return jwt.serialize();
    }
}
package com.smartcard.equipment.security;

/** Trust-store boundary; production implementation is backed by MySQL. */
public interface CardTrustStore {

    TrustedCardKey findByFingerprint(byte[] fingerprint) throws CardTrustException;

    void enroll(RsaCardIdentity identity) throws CardTrustException;

    void recordAuthentication(
            RsaCardIdentity identity,
            Long trustedKeyId,
            String result,
            String failureCode,
            String readerName) throws CardTrustException;
}

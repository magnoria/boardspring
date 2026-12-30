package com.sb.boardspring.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import javax.crypto.Cipher;
import javax.crypto.KeyAgreement;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.io.IOException;
import java.math.BigInteger;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.security.interfaces.ECPublicKey;
import java.security.spec.*;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.Base64;
import java.util.List;

/**
 * 브라우저 회사(구글·애플·모질라·MS)의 푸시 서버로 알림을 보낸다.
 *  - 내용은 받는 기기만 풀 수 있게 암호화한다 (RFC 8291). 푸시 서버도 읽지 못한다
 *  - 우리 서버가 보냈다는 것은 VAPID 서명으로 증명한다 (RFC 8292)
 */
@Component
public class WebPush {
    private static final Logger log = LoggerFactory.getLogger(WebPush.class);
    private static final Base64.Encoder B64 = Base64.getUrlEncoder().withoutPadding();
    private static final Base64.Decoder UNB64 = Base64.getUrlDecoder();
    private static final ECParameterSpec P256 = p256();
    private static final int TTL_SECONDS = 24 * 60 * 60;   // 휴대폰이 꺼져 있으면 하루까지 기다린다

    // 회원이 보낸 주소로 서버가 요청하므로, 알려진 푸시 서버가 아니면 거절한다 (내부 주소로 요청하게 만드는 공격 막기)
    private static final List<String> HOSTS = List.of("fcm.googleapis.com", "web.push.apple.com");
    private static final List<String> HOST_SUFFIXES = List.of(".push.apple.com", ".push.services.mozilla.com", ".notify.windows.com");

    private final String subject;
    private final String publicKey;
    private final PrivateKey privateKey;
    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(5)).followRedirects(HttpClient.Redirect.NEVER).build();

    public WebPush(@Value("${push.public-key:}") String publicKey, @Value("${push.private-key:}") String privateKey,
                   @Value("${push.subject}") String subject) {
        this.subject = subject;
        PrivateKey key = null;
        if (!publicKey.isBlank() && !privateKey.isBlank()) {
            try {
                key = privateKey(privateKey.strip());
                requirePair(key, publicKey(UNB64.decode(publicKey.strip())));
            } catch (GeneralSecurityException | IllegalArgumentException e) {
                key = null;
                log.error("푸시 알림 키가 올바르지 않아 푸시 알림을 끕니다. (06-push-setup.sh 확인)");
            }
        }
        this.privateKey = key;
        this.publicKey = key == null ? null : publicKey.strip();
    }

    /** 키가 없으면 null → 화면이 알림 받기 버튼을 숨긴다 */
    public String publicKey() { return publicKey; }

    public static boolean isPushServer(String endpoint) {
        try {
            URI uri = new URI(endpoint);
            String host = uri.getHost();
            return "https".equals(uri.getScheme()) && host != null && uri.getUserInfo() == null
                    && (uri.getPort() == -1 || uri.getPort() == 443)
                    && (HOSTS.contains(host) || HOST_SUFFIXES.stream().anyMatch(host::endsWith));
        } catch (java.net.URISyntaxException e) {
            return false;
        }
    }

    /** 푸시 서버가 돌려준 상태 코드. 201 성공, 404·410 은 더 이상 없는 기기 */
    public int send(String endpoint, String p256dh, String auth, String payload)
            throws GeneralSecurityException, IOException, InterruptedException {
        URI uri = URI.create(endpoint);
        HttpRequest request = HttpRequest.newBuilder(uri).timeout(Duration.ofSeconds(10))
                .header("TTL", String.valueOf(TTL_SECONDS))
                .header("Urgency", "high")   // 화면이 꺼진 휴대폰에도 바로
                .header("Content-Encoding", "aes128gcm")
                .header("Content-Type", "application/octet-stream")
                .header("Authorization", "vapid t=" + token("https://" + uri.getHost(), Instant.now()) + ", k=" + publicKey)
                .POST(HttpRequest.BodyPublishers.ofByteArray(encrypt(payload, p256dh, auth)))
                .build();
        return http.send(request, HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    static byte[] encrypt(String payload, String p256dh, String auth) throws GeneralSecurityException {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        byte[] salt = new byte[16];
        new SecureRandom().nextBytes(salt);
        KeyPair once = generator.generateKeyPair();   // 알림마다 새 키
        return encrypt(payload, UNB64.decode(p256dh), UNB64.decode(auth), once.getPrivate(), raw((ECPublicKey) once.getPublic()), salt);
    }

    static byte[] encrypt(String payload, byte[] device, byte[] auth, PrivateKey ours, byte[] oursPublic, byte[] salt)
            throws GeneralSecurityException {
        if (auth.length != 16) throw new InvalidKeyException("auth");
        KeyAgreement agreement = KeyAgreement.getInstance("ECDH");
        agreement.init(ours);
        agreement.doPhase(publicKey(device), true);
        byte[] secret = hmac(hmac(auth, agreement.generateSecret()),
                concat(ascii("WebPush: info\0"), device, oursPublic, new byte[]{1}));
        byte[] pseudoRandom = hmac(salt, secret);
        byte[] key = Arrays.copyOf(hmac(pseudoRandom, ascii("Content-Encoding: aes128gcm\0\1")), 16);
        byte[] nonce = Arrays.copyOf(hmac(pseudoRandom, ascii("Content-Encoding: nonce\0\1")), 12);

        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"), new GCMParameterSpec(128, nonce));
        byte[] sealed = cipher.doFinal(concat(payload.getBytes(StandardCharsets.UTF_8), new byte[]{2}));
        byte[] header = ByteBuffer.allocate(21).put(salt).putInt(4096).put((byte) oursPublic.length).array();
        return concat(header, oursPublic, sealed);
    }

    private String token(String audience, Instant now) throws GeneralSecurityException {
        String unsigned = B64.encodeToString(ascii("{\"typ\":\"JWT\",\"alg\":\"ES256\"}")) + "." + B64.encodeToString(
                ascii("{\"aud\":\"" + audience + "\",\"exp\":" + now.plus(Duration.ofHours(12)).getEpochSecond() + ",\"sub\":\"" + subject + "\"}"));
        Signature signature = Signature.getInstance("SHA256withECDSAinP1363Format");
        signature.initSign(privateKey);
        signature.update(ascii(unsigned));
        return unsigned + "." + B64.encodeToString(signature.sign());
    }

    private static void requirePair(PrivateKey priv, PublicKey pub) throws GeneralSecurityException {
        byte[] probe = ascii("probe");
        Signature signature = Signature.getInstance("SHA256withECDSA");
        signature.initSign(priv);
        signature.update(probe);
        byte[] signed = signature.sign();
        signature.initVerify(pub);
        signature.update(probe);
        if (!signature.verify(signed)) throw new InvalidKeyException("pair");
    }

    static PrivateKey privateKey(String base64) throws GeneralSecurityException {
        return KeyFactory.getInstance("EC").generatePrivate(new ECPrivateKeySpec(new BigInteger(1, UNB64.decode(base64)), P256));
    }

    // 65바이트: 0x04 + x + y
    private static PublicKey publicKey(byte[] raw) throws GeneralSecurityException {
        if (raw.length != 65 || raw[0] != 4) throw new InvalidKeyException("p256dh");
        return KeyFactory.getInstance("EC").generatePublic(new ECPublicKeySpec(new ECPoint(
                new BigInteger(1, Arrays.copyOfRange(raw, 1, 33)), new BigInteger(1, Arrays.copyOfRange(raw, 33, 65))), P256));
    }

    static byte[] raw(ECPublicKey key) {
        byte[] out = new byte[65];
        out[0] = 4;
        copy(key.getW().getAffineX(), out, 33);
        copy(key.getW().getAffineY(), out, 65);
        return out;
    }

    private static void copy(BigInteger number, byte[] out, int end) {
        byte[] bytes = number.toByteArray();   // 앞에 0 이 하나 붙거나 32바이트보다 짧을 수 있다
        int length = Math.min(32, bytes.length);
        System.arraycopy(bytes, bytes.length - length, out, end - length, length);
    }

    private static ECParameterSpec p256() {
        try {
            AlgorithmParameters parameters = AlgorithmParameters.getInstance("EC");
            parameters.init(new ECGenParameterSpec("secp256r1"));
            return parameters.getParameterSpec(ECParameterSpec.class);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] hmac(byte[] key, byte[] data) throws GeneralSecurityException {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(key, "HmacSHA256"));
        return mac.doFinal(data);
    }

    private static byte[] ascii(String text) { return text.getBytes(StandardCharsets.US_ASCII); }

    private static byte[] concat(byte[]... parts) {
        ByteBuffer buffer = ByteBuffer.allocate(Arrays.stream(parts).mapToInt(part -> part.length).sum());
        for (byte[] part : parts) buffer.put(part);
        return buffer.array();
    }
}

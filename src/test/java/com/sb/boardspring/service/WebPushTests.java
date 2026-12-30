package com.sb.boardspring.service;

import org.junit.jupiter.api.Test;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class WebPushTests {
    static final String DEVICE = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
    static final String AUTH = "BTBZMqHH6r4Tts7J_aSIgg";

    static byte[] un(String base64) { return Base64.getUrlDecoder().decode(base64); }

    // RFC 8291 5장의 예제와 한 글자도 다르지 않아야 브라우저가 풀 수 있다
    @Test
    void encryptsExactlyLikeTheStandardExample() throws Exception {
        byte[] body = WebPush.encrypt("When I grow up, I want to be a watermelon", un(DEVICE), un(AUTH),
                WebPush.privateKey("yfWPiYE-n46HLnH0KqZOF1fJJU3MYrct3AELtAQ-oRw"),
                un("BP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A8"),
                un("DGv6ra1nlYgDCS1FRnbzlw"));
        assertThat(Base64.getUrlEncoder().withoutPadding().encodeToString(body)).isEqualTo(
                "DGv6ra1nlYgDCS1FRnbzlwAAEABBBP4z9KsN6nGRTbVYI_c7VJSPQTBtkgcy27mlmlMoZIIgDll6e3vCYLocInmYWAmS6TlzAC8wEqKK6PBru3jl7A_yl95bQpu6cVPTpK4Mqgkf1CXztLVBSt2Ks3oZwbuwXPXLWyouBWLVWGNWQexSgSxsj_Qulcy4a-fN");
    }

    @Test
    void everyMessageUsesANewKeyAndBadDevicesAreRejected() throws Exception {
        assertThat(WebPush.encrypt("같은 내용", DEVICE, AUTH)).isNotEqualTo(WebPush.encrypt("같은 내용", DEVICE, AUTH));
        String offCurve = "BAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAE";
        for (String bad : new String[]{"", "AAAA", offCurve})
            assertThatThrownBy(() -> WebPush.encrypt("", bad, AUTH)).isInstanceOf(Exception.class);
        assertThatThrownBy(() -> WebPush.encrypt("", DEVICE, "AAAA")).isInstanceOf(Exception.class);
    }

    @Test
    void sendsOnlyToKnownPushServers() {
        for (String ok : new String[]{"https://fcm.googleapis.com/fcm/send/a:b", "https://web.push.apple.com/Qa",
                "https://updates.push.services.mozilla.com/wpush/v2/a", "https://wns2-ln2p.notify.windows.com/w/?token=a%3d"})
            assertThat(WebPush.isPushServer(ok)).as(ok).isTrue();
        for (String bad : new String[]{"http://fcm.googleapis.com/a", "https://127.0.0.1/a", "https://localhost:8080/a",
                "https://fcm.googleapis.com.evil.test/a", "https://evilnotify.windows.com/a", "https://fcm.googleapis.com:8443/a",
                "https://fcm.googleapis.com@evil.test/a", "https://evil.test/?https://fcm.googleapis.com", "file:///etc/passwd", "", "a b"})
            assertThat(WebPush.isPushServer(bad)).as(bad).isFalse();
    }

    @Test
    void turnsOffWithoutAMatchingKeyPair() throws Exception {
        String[] one = keys(), other = keys();
        assertThat(new WebPush("", "", "https://example.test").publicKey()).isNull();
        assertThat(new WebPush("깨진 값", "x", "https://example.test").publicKey()).isNull();
        assertThat(new WebPush(one[0], other[1], "https://example.test").publicKey()).isNull();
        assertThat(new WebPush(one[0], one[1], "https://example.test").publicKey()).isEqualTo(one[0]);
    }

    public static String[] keys() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
        generator.initialize(new ECGenParameterSpec("secp256r1"));
        KeyPair pair = generator.generateKeyPair();
        Base64.Encoder encoder = Base64.getUrlEncoder().withoutPadding();
        return new String[]{encoder.encodeToString(WebPush.raw((ECPublicKey) pair.getPublic())),
                encoder.encodeToString(((ECPrivateKey) pair.getPrivate()).getS().toByteArray())};
    }
}

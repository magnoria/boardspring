package com.sb.boardspring.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

// 짧게 쓰는 받기 주소
//   토큰(Authorization 헤더)을 붙여 fetch 로 받으면 1GB 파일이 통째로 브라우저 메모리에 올라감.
//   그래서 관리자가 "받기"를 누르면 5분 동안만 쓸 수 있는 무작위 주소를 만들어 주고,
//   브라우저가 그 주소로 직접 내려받게 한다 (진행률·이어받기도 브라우저가 처리).
//   주소 자체가 비밀번호 역할 → 길게(256비트) 무작위로, 5분 뒤 자동 만료
@Service
public class DownloadLinkService {

    private static final long TTL_MS = 5 * 60 * 1000L;
    private final SecureRandom random = new SecureRandom();
    private final Map<String, Link> links = new ConcurrentHashMap<>();

    private record Link(Long fileId, long expiresAt) {
    }

    public String create(Long fileId) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        links.put(token, new Link(fileId, System.currentTimeMillis() + TTL_MS));
        return token;
    }

    public Long resolve(String token) {
        Link link = links.get(token);
        if (link == null || link.expiresAt() < System.currentTimeMillis()) {
            if (link != null) links.remove(token);
            throw new IllegalArgumentException("받기 주소가 만료되었습니다. 파일함에서 다시 받기를 눌러 주세요.");
        }
        return link.fileId();
    }

    @Scheduled(fixedDelay = 10 * 60 * 1000L)
    void cleanExpired() {
        long now = System.currentTimeMillis();
        links.values().removeIf(l -> l.expiresAt() < now);
    }
}

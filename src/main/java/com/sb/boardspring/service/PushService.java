package com.sb.boardspring.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sb.boardspring.entity.PushSubscription;
import com.sb.boardspring.entity.User;
import com.sb.boardspring.entity.UserStatus;
import com.sb.boardspring.exception.ForbiddenException;
import com.sb.boardspring.repository.PushSubscriptionRepository;
import com.sb.boardspring.repository.UserRepository;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.server.ResponseStatusException;

import java.net.URI;
import java.security.GeneralSecurityException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

// 앱을 닫아 두어도 휴대폰에 뜨는 알림. 알림 종(NotificationService)에 저장된 것을 등록된 기기로도 보낸다
@Service
public class PushService {
    private static final Logger log = LoggerFactory.getLogger(PushService.class);
    private static final int MAX_DEVICES = 10;

    /** 알림 종에 저장할 때 함께 알리는 신호. id 는 누르면 읽음으로 바꿀 알림 (없으면 null) */
    public record Message(Long recipientId, String title, String body, String path, Long id) {}
    /** 방금 등록한 기기 하나에만 보내는 확인 알림 */
    public record Registered(Long recipientId, Long deviceId) {}
    private record Payload(String title, String body, String path, Long id) {}

    private final PushSubscriptionRepository devices;
    private final UserRepository users;
    private final WebPush webPush;
    private final ObjectMapper json;
    private final ApplicationEventPublisher events;
    private final String demoEmail;

    // 푸시 서버가 느려도 댓글 저장이 기다리지 않게 따로 보낸다. 너무 밀리면 버린다 (알림 종에는 남아 있음)
    private final ThreadPoolExecutor sender = new ThreadPoolExecutor(4, 4, 30, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(1000), task -> {
                Thread thread = new Thread(task, "push-sender");
                thread.setDaemon(true);
                return thread;
            }, (task, pool) -> log.warn("푸시 알림이 너무 밀려 하나를 보내지 않았습니다."));

    public PushService(PushSubscriptionRepository devices, UserRepository users, WebPush webPush, ObjectMapper json,
                       ApplicationEventPublisher events, @Value("${demo.email:demo@boardspring.demo}") String demoEmail) {
        this.devices = devices;
        this.users = users;
        this.webPush = webPush;
        this.json = json;
        this.events = events;
        this.demoEmail = demoEmail;
        sender.allowCoreThreadTimeOut(true);
    }

    public String publicKey() { return webPush.publicKey(); }

    // 이 기기로 알림 받기. 화면을 열 때마다 다시 불러도 된다. issuedAt: 요청에 쓴 토큰을 받은 때
    @Transactional
    public void register(Long userId, Instant issuedAt, String endpoint, String p256dh, String auth) {
        if (userId == null) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (webPush.publicKey() == null) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "지금은 휴대폰 알림을 쓸 수 없습니다.");
        // 같은 회원의 등록이 겹치면 하나씩 처리하도록 행을 잠근다
        User user = users.findByIdForUpdate(userId).orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED));
        if (user.getStatus() != UserStatus.APPROVED) throw new ForbiddenException("승인된 회원만 알림을 받을 수 있습니다.");
        if (demoEmail.equalsIgnoreCase(user.getEmail())) throw new ForbiddenException("체험 계정으로는 휴대폰 알림을 받을 수 없습니다.");
        // 비밀번호를 바꾼 뒤에도 옛 토큰은 최대 1시간 쓸 수 있다. 잃어버린 기기가 그사이 다시 등록하지 못하게 막는다
        // (토큰의 시각은 초 단위라 초로 맞춰 비교)
        if (user.getPasswordChangedAt() != null && issuedAt.isBefore(user.getPasswordChangedAt().truncatedTo(ChronoUnit.SECONDS)))
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "비밀번호가 바뀌었습니다. 다시 로그인하세요.");
        requireUsable(endpoint, p256dh, auth);

        PushSubscription known = devices.findByEndpoint(endpoint).orElse(null);
        if (known != null && known.getUser().getId().equals(userId)) {
            known.update(user, p256dh, auth);
            return;
        }
        if (known != null) {   // 다른 회원이 쓰던 기기
            devices.delete(known);
            devices.flush();
        }
        PushSubscription added = devices.saveAndFlush(new PushSubscription(user, endpoint, p256dh, auth));

        List<PushSubscription> mine = devices.findByUserIdOrderByIdAsc(userId);
        if (mine.size() > MAX_DEVICES) devices.deleteAll(mine.subList(0, mine.size() - MAX_DEVICES));
        events.publishEvent(new Registered(userId, added.getId()));
    }

    private static void requireUsable(String endpoint, String p256dh, String auth) {
        if (endpoint == null || p256dh == null || auth == null || endpoint.length() > PushSubscription.ENDPOINT_MAX
                || p256dh.length() > 100 || auth.length() > 40 || !WebPush.isPushServer(endpoint))
            throw new IllegalArgumentException("이 브라우저에서는 휴대폰 알림을 받을 수 없습니다.");
        try {
            WebPush.encrypt("", p256dh, auth);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw new IllegalArgumentException("기기 정보가 올바르지 않습니다. 알림을 껐다가 다시 켜 주세요.");
        }
    }

    // 저장이 확정된 뒤에만 보낸다. 롤백된 댓글의 알림은 가지 않는다
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onSaved(Message message) {
        if (webPush.publicKey() != null) sender.execute(() -> deliver(message, null));
    }

    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void onRegistered(Registered device) {
        Message hello = new Message(device.recipientId(), "알림을 켰습니다", "이제 새 소식이 이 기기로 옵니다.", "/", null);
        sender.execute(() -> deliver(hello, device.deviceId()));
    }

    // onlyDevice 가 null 이면 회원의 모든 기기
    private void deliver(Message message, Long onlyDevice) {
        try {
            List<PushSubscription> targets = devices.findSendable(message.recipientId()).stream()
                    .filter(device -> onlyDevice == null || onlyDevice.equals(device.getId())).toList();
            if (targets.isEmpty()) return;
            String payload = json.writeValueAsString(new Payload(message.title(), message.body(), message.path(), message.id()));
            targets.forEach(device -> send(device, payload));
        } catch (JsonProcessingException | RuntimeException e) {
            log.warn("푸시 알림 준비 실패: 회원 {} ({})", message.recipientId(), e.getClass().getSimpleName());
        }
    }

    private void send(PushSubscription device, String payload) {
        try {
            int status = webPush.send(device.getEndpoint(), device.getP256dh(), device.getAuth(), payload);
            if (status == 404 || status == 410) devices.deleteDevice(device.getId());   // 알림을 껐거나 앱을 지운 기기
            else if (status >= 300) log.warn("푸시 서버 {} 가 거절: {}", URI.create(device.getEndpoint()).getHost(), status);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } catch (Exception e) {
            // 오류 문구에 기기 주소가 들어갈 수 있어 종류만 남긴다
            log.warn("푸시 알림 보내기 실패: 기기 {} ({})", device.getId(), e.getClass().getSimpleName());
        }
    }

    @PreDestroy
    void stop() { sender.shutdownNow(); }
}

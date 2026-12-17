package com.sb.boardspring.config;

import com.sb.boardspring.entity.User;
import com.sb.boardspring.repository.UserRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.util.UUID;

// 포트폴리오용 "체험 계정" 을 서버가 켜질 때 준비
//  - 없으면 만들고(일반 회원 USER, 승인됨), 있으면 그대로 둠
//  - 비밀번호는 무작위 → 아무도 모름. 로그인은 /api/users/demo-login 버튼으로만
//  - 끄려면 demo.enabled=false (환경 변수 DEMO_ENABLED=false)
@Component
public class DemoAccountInitializer implements ApplicationRunner {

    public static final String DEMO_NAME = "체험 계정";

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final boolean enabled;
    private final String demoEmail;

    public DemoAccountInitializer(UserRepository userRepository, PasswordEncoder passwordEncoder,
                                  @Value("${demo.enabled:true}") boolean enabled,
                                  @Value("${demo.email:demo@boardspring.demo}") String demoEmail) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.enabled = enabled;
        this.demoEmail = demoEmail;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!enabled || userRepository.findByEmail(demoEmail).isPresent()) return;

        User demo = new User(DEMO_NAME, demoEmail, passwordEncoder.encode(UUID.randomUUID().toString()));
        demo.approve();
        userRepository.save(demo);
    }
}

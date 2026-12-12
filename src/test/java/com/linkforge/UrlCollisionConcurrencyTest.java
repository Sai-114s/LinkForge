package com.linkforge;

import com.linkforge.dto.CreateUrlRequest;
import com.linkforge.dto.CreateUrlResponse;
import com.linkforge.entity.User;
import com.linkforge.repository.UrlRepository;
import com.linkforge.repository.UserRepository;
import com.linkforge.service.UrlService;
import com.linkforge.util.ShortCodeGenerator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;

@SpringBootTest
@ActiveProfiles("test")
class UrlCollisionConcurrencyTest {

    @Autowired
    private UrlService urlService;

    @Autowired
    private UrlRepository urlRepository;

    @Autowired
    private UserRepository userRepository;

    @MockitoBean
    private ShortCodeGenerator shortCodeGenerator;

    private Long userId;

    @BeforeEach
    void setUpUser() {
        userId = userRepository.findByEmailIgnoreCase("collision@example.com")
                .map(User::getId)
                .orElseGet(() -> userRepository.saveAndFlush(
                        new User("Collision", "collision@example.com", "hash")).getId());
    }

    @Test
    void shouldSafelyRecoverFromSimultaneousShortCodeCollisionsUsingDatabaseUniqueConstraint() throws Exception {
        int threads = 4;
        AtomicInteger calls = new AtomicInteger(0);
        when(shortCodeGenerator.generate()).thenAnswer(invocation -> {
            int n = calls.getAndIncrement();
            // Force all 4 threads to collide on "col001" before falling back to unique codes
            if (n < threads) {
                return "col001";
            }
            return "uniq0" + n;
        });

        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threads);

        try {
            List<Callable<CreateUrlResponse>> tasks = new ArrayList<>();
            for (int i = 0; i < threads; i++) {
                final int index = i;
                tasks.add(() -> {
                    readyLatch.countDown();
                    startLatch.await(5, TimeUnit.SECONDS);
                    return urlService.createShortUrl(
                            new CreateUrlRequest("https://example.com/collide/" + index),
                            userId
                    );
                });
            }

            List<Future<CreateUrlResponse>> futures = new ArrayList<>();
            for (Callable<CreateUrlResponse> task : tasks) {
                futures.add(executor.submit(task));
            }

            assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();
            startLatch.countDown();

            Set<String> shortCodes = new HashSet<>();
            for (Future<CreateUrlResponse> future : futures) {
                CreateUrlResponse response = future.get(10, TimeUnit.SECONDS);
                shortCodes.add(response.shortCode());
                assertThat(urlRepository.existsByShortCode(response.shortCode())).isTrue();
            }

            assertThat(shortCodes).hasSize(threads);
            assertThat(shortCodes).contains("col001");
        } finally {
            executor.shutdownNow();
        }
    }
}

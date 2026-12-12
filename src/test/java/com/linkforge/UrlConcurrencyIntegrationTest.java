package com.linkforge;

import com.linkforge.dto.CreateUrlRequest;
import com.linkforge.dto.CreateUrlResponse;
import com.linkforge.entity.User;
import com.linkforge.repository.UrlRepository;
import com.linkforge.repository.UserRepository;
import com.linkforge.service.UrlService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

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

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class UrlConcurrencyIntegrationTest {

    @Autowired
    private UrlService urlService;

    @Autowired
    private UrlRepository urlRepository;

    @Autowired
    private UserRepository userRepository;

    private Long userId;

    @BeforeEach
    void setUpUser() {
        userId = userRepository.findByEmailIgnoreCase("concurrent@example.com")
                .map(User::getId)
                .orElseGet(() -> userRepository.saveAndFlush(
                        new User("Concurrent", "concurrent@example.com", "hash")).getId());
    }

    @Test
    void shouldGenerateUniqueShortCodesUnderConcurrentRequests() throws Exception {
        int threads = 16;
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
                            new CreateUrlRequest("https://example.com/concurrent/" + index),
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
        } finally {
            executor.shutdownNow();
        }
    }
}

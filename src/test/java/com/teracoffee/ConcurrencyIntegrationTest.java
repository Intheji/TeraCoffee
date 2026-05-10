package com.teracoffee;

import com.teracoffee.global.exception.BusinessException;
import com.teracoffee.global.exception.ErrorCode;
import com.teracoffee.menu.entity.Menu;
import com.teracoffee.order.dto.CreateOrderRequest;
import com.teracoffee.order.service.OrderService;
import com.teracoffee.point.dto.ChargePointRequest;
import com.teracoffee.point.entity.PointWallet;
import com.teracoffee.point.service.PointService;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;

class ConcurrencyIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private PointService pointService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("동시에 포인트를 충전해도 최종 잔액이 정확하다")
    void concurrentChargePoint() throws Exception {
        String userId = "user-1";
        int requestCount = 20;
        long chargeAmount = 1000L;

        jdbcTemplate.update(
                "insert into point_wallets (user_id, balance) values (?, ?)",
                userId,
                0
        );

        AtomicInteger successCount = new AtomicInteger();
        Queue<Throwable> unexpectedErrors = new ConcurrentLinkedQueue<>();

        runConcurrently(requestCount, () -> {
            try {
                pointService.charge(new ChargePointRequest(userId, chargeAmount));
                successCount.incrementAndGet();
            } catch (Throwable e) {
                unexpectedErrors.add(e);
            }
        });

        PointWallet wallet = findWallet(userId);

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successCount.get()).isEqualTo(requestCount);
        assertThat(wallet.getBalance()).isEqualTo(20000L);
        assertThat(pointHistoryRepository.findAll()).hasSize(requestCount);
    }

    @Test
    @DisplayName("동시에 주문해도 포인트 잔액이 음수가 되지 않는다")
    void concurrentOrderPayment() throws Exception {
        String userId = "user-1";
        Menu menu = menuRepository.save(new Menu("아메리카노", 2800));

        pointService.charge(new ChargePointRequest(userId, 14000L));

        int requestCount = 10;
        AtomicInteger successCount = new AtomicInteger();
        AtomicInteger insufficientPointCount = new AtomicInteger();
        Queue<Throwable> unexpectedErrors = new ConcurrentLinkedQueue<>();

        runConcurrently(requestCount, () -> {
            try {
                orderService.createOrder(new CreateOrderRequest(userId, menu.getId()));
                successCount.incrementAndGet();
            } catch (BusinessException e) {
                if (e.getErrorCode() == ErrorCode.INSUFFICIENT_POINT) {
                    insufficientPointCount.incrementAndGet();
                    return;
                }

                unexpectedErrors.add(e);
            } catch (Throwable e) {
                unexpectedErrors.add(e);
            }
        });

        PointWallet wallet = findWallet(userId);
        long orderCount = orderRepository.findAll()
                .stream()
                .filter(order -> order.getUserId().equals(userId))
                .count();

        assertThat(unexpectedErrors).isEmpty();
        assertThat(successCount.get()).isEqualTo(5);
        assertThat(insufficientPointCount.get()).isEqualTo(5);
        assertThat(wallet.getBalance()).isZero();
        assertThat(orderCount).isEqualTo(5);
    }

    private void runConcurrently(int threadCount, ThrowingRunnable task) throws Exception {
        var executorService = Executors.newFixedThreadPool(threadCount);
        CountDownLatch readyLatch = new CountDownLatch(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threadCount);

        for (int i = 0; i < threadCount; i++) {
            executorService.submit(() -> {
                readyLatch.countDown();

                try {
                    startLatch.await();
                    task.run();
                } catch (Exception e) {
                    throw new RuntimeException(e);
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        // 모든 스레드를 같은 시점에 출발시켜서 실제 동시 요청 상황에 가깝게 검증
        assertThat(readyLatch.await(5, TimeUnit.SECONDS)).isTrue();

        startLatch.countDown();

        assertThat(doneLatch.await(10, TimeUnit.SECONDS)).isTrue();

        executorService.shutdown();
    }

    private PointWallet findWallet(String userId) {
        return pointWalletRepository.findAll()
                .stream()
                .filter(wallet -> wallet.getUserId().equals(userId))
                .findFirst()
                .orElseThrow();
    }

    @FunctionalInterface
    private interface ThrowingRunnable {
        void run() throws Exception;
    }
}
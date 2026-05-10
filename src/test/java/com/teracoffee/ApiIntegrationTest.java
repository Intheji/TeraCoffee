package com.teracoffee;

import com.teracoffee.menu.entity.Menu;
import com.teracoffee.order.dto.CreateOrderRequest;
import com.teracoffee.order.dto.CreateOrderResponse;
import com.teracoffee.order.service.OrderService;
import com.teracoffee.point.dto.ChargePointRequest;
import com.teracoffee.point.service.PointService;
import java.sql.Timestamp;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
class ApiIntegrationTest extends IntegrationTestSupport {

    @Autowired
    private PointService pointService;

    @Autowired
    private OrderService orderService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("활성화된 메뉴 목록을 조회한다")
    void getMenus() throws Exception {
        menuRepository.save(new Menu("아메리카노", 2800));
        menuRepository.save(new Menu("카페라떼", 3000));

        Menu inactiveMenu = new Menu("시즌 종료 메뉴", 6000);
        inactiveMenu.deactivate();
        menuRepository.save(inactiveMenu);

        mockMvc.perform(get("/api/v1/menus"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(2)))
                .andExpect(jsonPath("$[0].name").value("아메리카노"))
                .andExpect(jsonPath("$[0].price").value(2800))
                .andExpect(jsonPath("$[1].name").value("카페라떼"))
                .andExpect(jsonPath("$[1].price").value(3000));
    }

    @Test
    @DisplayName("포인트를 충전한다")
    void chargePoint() throws Exception {
        mockMvc.perform(post("/api/v1/points/charges")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-1",
                                  "amount": 10000
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("user-1"))
                .andExpect(jsonPath("$.chargedAmount").value(10000))
                .andExpect(jsonPath("$.balance").value(10000));

        assertThat(pointWalletRepository.findAll()).hasSize(1);
        assertThat(pointHistoryRepository.findAll()).hasSize(1);
    }

    @Test
    @DisplayName("충전 금액이 0 이하이면 실패한다")
    void chargePointWithInvalidAmount() throws Exception {
        mockMvc.perform(post("/api/v1/points/charges")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-1",
                                  "amount": 0
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_INPUT"));

        assertThat(pointWalletRepository.findAll()).isEmpty();
    }

    @Test
    @DisplayName("주문 결제 시 포인트를 차감하고 주문 이벤트를 저장한다")
    void createOrder() throws Exception {
        Menu menu = menuRepository.save(new Menu("아메리카노", 2800));
        pointService.charge(new ChargePointRequest("user-1", 10000L));

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-1",
                                  "menuId": %d
                                }
                                """.formatted(menu.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value("user-1"))
                .andExpect(jsonPath("$.menuId").value(menu.getId()))
                .andExpect(jsonPath("$.menuName").value("아메리카노"))
                .andExpect(jsonPath("$.paymentAmount").value(2800))
                .andExpect(jsonPath("$.status").value("PAID"));

        assertThat(pointWalletRepository.findAll().getFirst().getBalance()).isEqualTo(7200);
        assertThat(orderRepository.findAll()).hasSize(1);
        assertThat(orderOutboxRepository.findAll()).hasSize(1);
    }

    @Test
    @DisplayName("포인트 잔액이 부족하면 주문에 실패한다")
    void createOrderWithInsufficientPoint() throws Exception {
        Menu menu = menuRepository.save(new Menu("아메리카노", 2800));
        pointService.charge(new ChargePointRequest("user-1", 1000L));

        mockMvc.perform(post("/api/v1/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "userId": "user-1",
                                  "menuId": %d
                                }
                                """.formatted(menu.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INSUFFICIENT_POINT"));

        assertThat(orderRepository.findAll()).isEmpty();
    }

    @Test
    @DisplayName("최근 7일간 주문 수 기준 인기 메뉴 3개를 조회한다")
    void getPopularMenus() throws Exception {
        Menu americano = menuRepository.save(new Menu("아메리카노", 2800));
        Menu latte = menuRepository.save(new Menu("카페라떼", 3000));
        Menu vanilla = menuRepository.save(new Menu("바닐라라떼", 3200));
        Menu coldBrew = menuRepository.save(new Menu("콜드브루", 3000));

        pointService.charge(new ChargePointRequest("user-1", 100000L));

        orderRepeatedly("user-1", americano, 3);
        orderRepeatedly("user-1", latte, 2);
        orderRepeatedly("user-1", vanilla, 1);

        for (int i = 0; i < 5; i++) {
            CreateOrderResponse response = orderService.createOrder(new CreateOrderRequest("user-1", coldBrew.getId()));
            makeOrderOld(response.orderId());
        }

        mockMvc.perform(get("/api/v1/menus/popular"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[0].name").value("아메리카노"))
                .andExpect(jsonPath("$[0].orderCount").value(3))
                .andExpect(jsonPath("$[1].name").value("카페라떼"))
                .andExpect(jsonPath("$[1].orderCount").value(2))
                .andExpect(jsonPath("$[2].name").value("바닐라라떼"))
                .andExpect(jsonPath("$[2].orderCount").value(1));
    }

    private void orderRepeatedly(String userId, Menu menu, int count) {
        for (int i = 0; i < count; i++) {
            orderService.createOrder(new CreateOrderRequest(userId, menu.getId()));
        }
    }

    private void makeOrderOld(Long orderId) {
        LocalDateTime oldDateTime = LocalDateTime.now().minusDays(8);
        jdbcTemplate.update(
                "update orders set ordered_at = ? where id = ?",
                Timestamp.valueOf(oldDateTime),
                orderId
        );
    }

}

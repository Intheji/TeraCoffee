package com.teracoffee;

import com.teracoffee.event.outbox.repository.OrderOutboxRepository;
import com.teracoffee.menu.repository.MenuRepository;
import com.teracoffee.order.repository.OrderRepository;
import com.teracoffee.point.repository.PointHistoryRepository;
import com.teracoffee.point.repository.PointWalletRepository;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
public abstract class IntegrationTestSupport {

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected MenuRepository menuRepository;

    @Autowired
    protected PointWalletRepository pointWalletRepository;

    @Autowired
    protected PointHistoryRepository pointHistoryRepository;

    @Autowired
    protected OrderRepository orderRepository;

    @Autowired
    protected OrderOutboxRepository orderOutboxRepository;

    @BeforeEach
    void cleanDatabase() {
        orderOutboxRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        pointHistoryRepository.deleteAllInBatch();
        pointWalletRepository.deleteAllInBatch();
        menuRepository.deleteAllInBatch();
    }
}
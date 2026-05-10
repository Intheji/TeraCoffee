package com.teracoffee.event.outbox.service;

import com.teracoffee.event.outbox.entity.OrderOutbox;
import com.teracoffee.event.outbox.repository.OrderOutboxRepository;
import com.teracoffee.global.exception.BusinessException;
import com.teracoffee.global.exception.ErrorCode;
import com.teracoffee.order.dto.OrderEventPayload;
import com.teracoffee.order.entity.Order;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;


@Service
@RequiredArgsConstructor
public class OrderEventService {

    private final OrderOutboxRepository orderOutboxRepository;
    private final OrderOutboxSender orderOutboxSender;
    private final ObjectMapper objectMapper;

    public void saveAndSendAfterCommit(Order order) {
        OrderEventPayload payload = OrderEventPayload.from(order);

        // 주문 트랜잭션이랑 외부 전송 실패를 분리하기 위해서 먼저 outbox에 전송 대상을 저장
        OrderOutbox outbox = orderOutboxRepository.save(
                OrderOutbox.pending(order.getId(), toJson(payload))
        );

        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    // 주문 데이터가 커밋된 뒤에만 외부 데이터 쪽으로 전송
                    orderOutboxSender.send(outbox.getId());
                }
            });
            return;
        }
        orderOutboxSender.send(outbox.getId());
    }

    private String toJson(OrderEventPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JacksonException e) {
            throw new BusinessException(ErrorCode.EVENT_PAYLOAD_CONVERT_FAILED);
        }
    }
}

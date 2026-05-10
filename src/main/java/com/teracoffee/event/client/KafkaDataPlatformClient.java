package com.teracoffee.event.client;

import com.teracoffee.global.exception.BusinessException;
import com.teracoffee.global.exception.ErrorCode;
import com.teracoffee.order.dto.OrderEventPayload;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@Profile("kafka")
@RequiredArgsConstructor
public class KafkaDataPlatformClient implements DataPlatformClient {

    private static final String TOPIC = "order-paid-events";

    private final KafkaTemplate<String, OrderEventPayload> kafkaTemplate;

    @Override
    public void send(OrderEventPayload payload) {
        try {
            kafkaTemplate.send(TOPIC, payload.userId(), payload)
                    .get(3, TimeUnit.SECONDS);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.ORDER_EVENT_SEND_FAILED, e);
        }
    }
}

package com.example.ledger.events;

import com.example.ledger.domain.LedgerEvent;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

@Component
public class LedgerEventPublisher {

    private final KafkaTemplate<String, LedgerEventMessage> kafkaTemplate;
    private final String topic;

    public LedgerEventPublisher(
            KafkaTemplate<String, LedgerEventMessage> kafkaTemplate,
            @Value("${ledger.kafka.topic}") String topic
    ) {
        this.kafkaTemplate = kafkaTemplate;
        this.topic = topic;
    }

    public void publishAll(List<LedgerEvent> events) {
        events.forEach(event -> kafkaTemplate.send(topic, event.accountId(), LedgerEventMessage.from(event)));
    }
}

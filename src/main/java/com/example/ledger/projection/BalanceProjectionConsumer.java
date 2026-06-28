package com.example.ledger.projection;

import com.example.ledger.domain.LedgerEvent;
import com.example.ledger.events.LedgerEventMessage;
import com.example.ledger.store.LedgerEventRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Component
public class BalanceProjectionConsumer {

    private final LedgerEventRepository repository;
    private final BalanceProjection projection;
    private final boolean rebuildOnStartup;

    public BalanceProjectionConsumer(
            LedgerEventRepository repository,
            BalanceProjection projection,
            @Value("${ledger.projection.rebuild-on-startup:true}") boolean rebuildOnStartup
    ) {
        this.repository = repository;
        this.projection = projection;
        this.rebuildOnStartup = rebuildOnStartup;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void rebuildProjection() {
        if (!rebuildOnStartup) {
            return;
        }

        List<LedgerEvent> events = repository.findAllOrdered();
        Map<String, BigDecimal> balances = new HashMap<>();
        for (LedgerEvent event : events) {
            BigDecimal current = balances.getOrDefault(event.accountId(), BigDecimal.ZERO);
            balances.put(event.accountId(), current.add(event.eventType().signed(event.amount())));
        }
        balances.forEach(projection::write);
    }

    @KafkaListener(topics = "${ledger.kafka.topic}", groupId = "${spring.kafka.consumer.group-id}")
    public void onEvent(LedgerEventMessage message) {
        BigDecimal replayedBalance = repository.currentBalance(message.accountId());
        projection.write(message.accountId(), replayedBalance);
    }
}

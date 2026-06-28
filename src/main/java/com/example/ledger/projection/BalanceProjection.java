package com.example.ledger.projection;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class BalanceProjection {

    private final StringRedisTemplate redisTemplate;
    private final String balancePrefix;

    public BalanceProjection(
            StringRedisTemplate redisTemplate,
            @Value("${ledger.redis.balance-prefix}") String balancePrefix
    ) {
        this.redisTemplate = redisTemplate;
        this.balancePrefix = balancePrefix;
    }

    public BigDecimal findCached(String accountId) {
        String value = redisTemplate.opsForValue().get(key(accountId));
        return value == null ? null : new BigDecimal(value);
    }

    public void write(String accountId, BigDecimal balance) {
        redisTemplate.opsForValue().set(key(accountId), balance.toPlainString());
    }

    private String key(String accountId) {
        return balancePrefix + accountId;
    }
}

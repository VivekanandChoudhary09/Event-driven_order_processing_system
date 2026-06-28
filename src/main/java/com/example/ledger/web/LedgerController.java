package com.example.ledger.web;

import com.example.ledger.api.BalanceResponse;
import com.example.ledger.api.SubmitTransactionRequest;
import com.example.ledger.api.TransactionResponse;
import com.example.ledger.domain.BalanceService;
import com.example.ledger.domain.LedgerService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
public class LedgerController {

    private final LedgerService ledgerService;
    private final BalanceService balanceService;

    public LedgerController(LedgerService ledgerService, BalanceService balanceService) {
        this.ledgerService = ledgerService;
        this.balanceService = balanceService;
    }

    @PostMapping("/transactions")
    @ResponseStatus(HttpStatus.ACCEPTED)
    public TransactionResponse submit(@Valid @RequestBody SubmitTransactionRequest request) {
        return ledgerService.submit(request);
    }

    @GetMapping("/accounts/{accountId}/balance")
    public BalanceResponse balance(@PathVariable String accountId) {
        return balanceService.getBalance(accountId);
    }
}

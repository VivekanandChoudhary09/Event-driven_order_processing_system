package com.example.ledger.api;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record SubmitTransactionRequest(
        @NotBlank @Size(max = 128) String idempotencyKey,
        @Valid @Size(min = 2, max = 100) List<EntryRequest> entries
) {
}

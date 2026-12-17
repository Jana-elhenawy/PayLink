package com.paylink.wallet.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Ledger-derived wallet balance snapshot (AC-03.1, AC-03.5, AC-05.2). */
@Schema(description = "Ledger-derived wallet balance snapshot")
public record WalletBalanceResponse(
    @Schema(description = "Internal wallet ID", example = "10") Integer walletId,
    @Schema(description = "ISO currency code", example = "EGP") String currencyCode,
    @Schema(
            description = "Spendable available balance derived from ledger entries",
            example = "647.50")
        BigDecimal availableBalance,
    @Schema(description = "Held balance reserved for in-flight payments", example = "352.50")
        BigDecimal heldBalance) {}

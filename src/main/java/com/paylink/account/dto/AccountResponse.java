package com.paylink.account.dto;

import com.paylink.domain.account.AccountRole;
import com.paylink.domain.account.UserAccount;
import com.paylink.domain.account.VerificationLevel;
import io.swagger.v3.oas.annotations.media.Schema;
import java.math.BigDecimal;

/** Account summary response; never exposes credentials or password hashes (AC-01.5). */
@Schema(description = "Account profile summary (never exposes credentials)")
public record AccountResponse(
    @Schema(description = "User account ID", example = "1") Integer userId,
    @Schema(description = "Owned wallet ID", example = "10") Integer walletId,
    @Schema(description = "Customer full name", example = "Ali Hassan") String fullName,
    @Schema(description = "Registered mobile number", example = "01012345678") String mobileNumber,
    @Schema(description = "Account role", example = "CUSTOMER") AccountRole role,
    @Schema(description = "Verification tier", example = "BASIC")
        VerificationLevel verificationLevel,
    @Schema(description = "Available balance when applicable", example = "0.00")
        BigDecimal availableBalance,
    @Schema(description = "Held balance when applicable", example = "0.00")
        BigDecimal heldBalance) {

  public static AccountResponse from(
      UserAccount account, Integer walletId, BigDecimal availableBalance, BigDecimal heldBalance) {
    return new AccountResponse(
        account.getId(),
        walletId,
        account.getFullName(),
        account.getMobileNumber(),
        account.getAccountRole(),
        account.getVerificationLevel(),
        availableBalance,
        heldBalance);
  }
}

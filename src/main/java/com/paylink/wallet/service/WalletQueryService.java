package com.paylink.wallet.service;

import com.paylink.common.security.AccessDeniedException;
import com.paylink.common.security.CurrentUser;
import com.paylink.domain.wallet.Wallet;
import com.paylink.ledger.repository.LedgerEntryRepository;
import com.paylink.ledger.service.LedgerService;
import com.paylink.wallet.dto.LedgerEntryResponse;
import com.paylink.wallet.dto.WalletBalanceResponse;
import com.paylink.wallet.exception.WalletNotFoundException;
import com.paylink.wallet.repository.WalletRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read-only service for wallet balances and newest-first ledger history (US-03, NFR-09).
 *
 * <p>Enforces strict ownership isolation: customers and agents can only view their own wallet.
 */
@Service
public class WalletQueryService {

  private final WalletRepository walletRepository;
  private final LedgerEntryRepository ledgerEntryRepository;
  private final LedgerService ledgerService;

  public WalletQueryService(
      WalletRepository walletRepository,
      LedgerEntryRepository ledgerEntryRepository,
      LedgerService ledgerService) {
    this.walletRepository = walletRepository;
    this.ledgerEntryRepository = ledgerEntryRepository;
    this.ledgerService = ledgerService;
  }

  @Transactional(readOnly = true)
  public WalletBalanceResponse getMyBalances(CurrentUser caller) {
    Wallet wallet = requireWalletForUser(caller.userId());
    return ledgerService.getBalances(wallet);
  }

  @Transactional(readOnly = true)
  public Page<LedgerEntryResponse> getMyHistory(CurrentUser caller, Pageable pageable) {
    Wallet wallet = requireWalletForUser(caller.userId());
    return ledgerEntryRepository
        .findByWalletIdOrderByCreatedAtDescIdDesc(wallet.getId(), pageable)
        .map(LedgerEntryResponse::from);
  }

  @Transactional(readOnly = true)
  public WalletBalanceResponse getWalletBalances(Integer walletId, CurrentUser caller) {
    Wallet wallet = requireOwnedWallet(walletId, caller);
    return ledgerService.getBalances(wallet);
  }

  @Transactional(readOnly = true)
  public Page<LedgerEntryResponse> getWalletHistory(
      Integer walletId, CurrentUser caller, Pageable pageable) {
    Wallet wallet = requireOwnedWallet(walletId, caller);
    return ledgerEntryRepository
        .findByWalletIdOrderByCreatedAtDescIdDesc(wallet.getId(), pageable)
        .map(LedgerEntryResponse::from);
  }

  private Wallet requireWalletForUser(Integer userId) {
    return walletRepository
        .findByUserAccountId(userId)
        .orElseThrow(() -> new WalletNotFoundException("Wallet not found for user " + userId));
  }

  private Wallet requireOwnedWallet(Integer walletId, CurrentUser caller) {
    // Return indistinguishable ACCESS_DENIED whether walletId exists or not (NFR-09.1).
    Wallet wallet =
        walletRepository
            .findById(walletId)
            .orElseThrow(() -> new AccessDeniedException("Access denied to wallet"));
    if (!wallet.getUserAccount().getId().equals(caller.userId())) {
      throw new AccessDeniedException("Access denied to wallet");
    }
    return wallet;
  }
}

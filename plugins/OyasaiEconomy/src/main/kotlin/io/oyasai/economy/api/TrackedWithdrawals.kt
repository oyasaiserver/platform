package io.oyasai.economy.api

import java.util.UUID

/** Optional capability of the existing OyasaiEconomyApi provider. Use one UUID per debit. */
interface TrackedWithdrawals : OyasaiEconomyApi {
  /** Positive amounts only. Reusing a pending or committed ID is rejected, never debited twice. */
  fun withdrawTracked(currency: String, uuid: UUID, amount: Long, requestId: UUID): EconomyOperation

  /** Verify the exact receipt. Never use a balance change or a matching amount as evidence. */
  fun withdrawalStatus(
      currency: String,
      uuid: UUID,
      amount: Long,
      requestId: UUID,
  ): WithdrawalStatus
}

enum class WithdrawalStatus {
  COMMITTED,
  ABSENT,
  /** Still in flight, different parameters, or the provider cannot establish the result. */
  UNKNOWN,
}

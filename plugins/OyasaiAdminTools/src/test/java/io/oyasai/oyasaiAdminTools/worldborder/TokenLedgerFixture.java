package io.oyasai.oyasaiAdminTools.worldborder;

import io.oyasai.economy.CurrencyPolicy;
import io.oyasai.economy.EconomyDatabase;
import io.oyasai.economy.OyasaiEconomyPlugin;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import kotlin.Unit;

/** Use the real FIFO writer and ledger without starting a Bukkit server. */
final class TokenLedgerFixture implements AutoCloseable {
  private final EconomyDatabase db;

  TokenLedgerFixture(OyasaiEconomyPlugin plugin, String path, UUID payer) {
    var token = new CurrencyPolicy("token", "Token", "", "", 100, 500, 1, 500, "token", Map.of(), true);
    db = new EconomyDatabase(path, List.of(token), 32, true, e -> Unit.INSTANCE, n -> Unit.INSTANCE);
    plugin.database = db;
    db.getLedgers().get("token").join(payer, "Builder");
  }

  boolean drain() {
    return db.drain();
  }

  @Override
  public void close() {
    db.close();
  }
}

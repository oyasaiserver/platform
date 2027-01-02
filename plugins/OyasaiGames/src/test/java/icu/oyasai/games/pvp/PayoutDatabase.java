package icu.oyasai.games.pvp;

import io.oyasai.economy.CurrencyPolicy;
import io.oyasai.economy.EconomyDatabase;
import io.oyasai.economy.MutationContext;
import io.oyasai.economy.api.EconomyOperation;
import io.oyasai.economy.api.EconomyResult;
import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import kotlin.Unit;

/** Real Economy FIFO and SQLite. Replace only the service/event boundary for the Games tests. */
final class PayoutDatabase implements AutoCloseable {
  private final EconomyDatabase db;

  PayoutDatabase(File folder, boolean startWorker) {
    var yen = new CurrencyPolicy("yen", "Yen", "", "", 0, 1000, 1, 1000, "yen", Map.of(), true);
    db = new EconomyDatabase(new File(folder, "test.db").getPath(), List.of(yen), 32, startWorker,
        failure -> { throw new AssertionError(failure); }, ignored -> Unit.INSTANCE);
  }

  void join(UUID id) {
    if (!db.getLedgers().get("yen").join(id, "Fictional")) throw new AssertionError();
  }

  EconomyOperation deposit(UUID id, long amount) {
    var saved = new CompletableFuture<Boolean>();
    var change = db.getLedgers().get("yen").change(
        id, amount, "api_deposit", new MutationContext(), saved, ignored -> true);
    return new EconomyOperation(change != null, saved.thenApply(ok ->
        ok && change != null
            ? new EconomyResult.Success(change.getNewBalance(), change.getDelta())
            : new EconomyResult.Failed("not saved")));
  }

  void start() {
    db.start();
  }

  void drain() {
    if (!db.drain()) throw new AssertionError("Economy worker failed");
  }

  // Let SQLite commit, then simulate losing the acknowledgement on the way back to the worker.
  void loseCommitReply() throws ReflectiveOperationException {
    drain();
    var connection = db.getConnection();
    var field = EconomyDatabase.class.getDeclaredField("connection");
    field.setAccessible(true);
    field.set(db, Proxy.newProxyInstance(getClass().getClassLoader(),
        new Class<?>[] {Connection.class}, (proxy, method, args) -> {
          try {
            var result = method.invoke(connection, args);
            if (method.getName().equals("commit")) throw new SQLException("lost commit reply");
            return result;
          } catch (InvocationTargetException e) {
            throw e.getCause();
          }
        }));
  }

  long balance(UUID id) {
    return db.getLedgers().get("yen").balance(id);
  }

  long deposits() {
    return db.queryLong("SELECT COUNT(*) FROM transactions WHERE reason='api_deposit'");
  }

  @Override
  public void close() {
    db.close();
  }
}

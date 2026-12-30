package icu.oyasai.games.tank

import java.lang.reflect.Proxy
import kotlin.test.Test
import kotlin.test.assertSame
import org.bukkit.World

class TankCaptureChangeEventTest {
  @Test
  fun `発火に使うハンドラー一覧を返せる`() {
    val world =
        Proxy.newProxyInstance(World::class.java.classLoader, arrayOf(World::class.java)) { _, _, _
          ->
          null
        } as World
    val event = TankCaptureChangeEvent(world, CaptureState.entries[0], CaptureState.entries[1])
    assertSame(TankCaptureChangeEvent.getHandlerList(), event.handlers)
  }
}

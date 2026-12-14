package com.regtime.testutil

import com.regtime.core.time.Clock
import com.regtime.core.time.TimePoint
import java.time.LocalDateTime
import java.time.ZoneId

/** Reloj controlable: [avanzar] mueve pared y monotónico; [reiniciarDispositivo] simula un reboot. */
class FakeClock(inicio: LocalDateTime, private val zona: ZoneId = ZoneId.of("America/Bogota")) : Clock {
  var wall: Long = inicio.atZone(zona).toInstant().toEpochMilli()
  var elapsed: Long = 1_000_000L
  var boot: Int = 1

  override fun nowWallMs() = wall

  override fun elapsedMs() = elapsed

  override fun bootCount() = boot

  override fun zone(): ZoneId = zona

  fun avanzarMin(min: Long) = avanzarMs(min * 60_000)

  fun avanzarMs(ms: Long) {
    wall += ms
    elapsed += ms
  }

  fun reiniciarDispositivo(apagadoMs: Long) {
    wall += apagadoMs
    elapsed = 5_000L
    boot += 1
  }

  fun ahora() = TimePoint.from(this)
}

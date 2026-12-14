package com.regtime.domain.dia

import com.regtime.domain.gatekeeper.EstadoTarea
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VencimientoTest {
  @Test
  fun `solo vencen pendientes y pospuestas con hora limite superada`() {
    assertTrue(Vencimiento.vence(EstadoTarea.PENDIENTE, 100, 100))
    assertTrue(Vencimiento.vence(EstadoTarea.POSPUESTA, 100, 200))
    assertFalse(Vencimiento.vence(EstadoTarea.PENDIENTE, 100, 99))
    assertFalse(Vencimiento.vence(EstadoTarea.PENDIENTE, null, 200))
    assertFalse(Vencimiento.vence(EstadoTarea.EN_PROGRESO, 100, 200))
    assertFalse(Vencimiento.vence(EstadoTarea.VERIFICADA, 100, 200))
    assertFalse(Vencimiento.vence(EstadoTarea.VENCIDA, 100, 200))
  }
}

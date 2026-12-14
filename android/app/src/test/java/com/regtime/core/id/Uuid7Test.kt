package com.regtime.core.id

import java.util.UUID
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class Uuid7Test {
  @Test
  fun `version, variante y timestamp`() {
    val ms = 1_765_000_000_123L
    val id = UUID.fromString(Uuid7.generate(ms))
    assertEquals(7, id.version())
    assertEquals(2, id.variant())
    assertEquals(ms, Uuid7.timestampOf(id.toString()))
  }

  @Test
  fun `ordenables por tiempo como texto`() {
    val a = Uuid7.generate(1_000L)
    val b = Uuid7.generate(2_000L)
    assertTrue(a < b)
  }
}

package com.regtime.core.id

import java.security.SecureRandom
import java.util.UUID

/**
 * UUID versión 7 (RFC 9562): 48 bits de epoch ms + aleatorio. Ordenable por tiempo y sin
 * colisiones entre dispositivo y nube (ADR-002).
 */
object Uuid7 {
  private val random = SecureRandom()

  fun generate(epochMs: Long = System.currentTimeMillis()): String {
    val bytes = ByteArray(16).also { random.nextBytes(it) }
    for (i in 0 until 6) bytes[i] = (epochMs ushr (40 - 8 * i)).toByte()
    bytes[6] = ((bytes[6].toInt() and 0x0F) or 0x70).toByte() // versión 7
    bytes[8] = ((bytes[8].toInt() and 0x3F) or 0x80).toByte() // variante RFC
    var msb = 0L
    var lsb = 0L
    for (i in 0 until 8) msb = (msb shl 8) or (bytes[i].toLong() and 0xFF)
    for (i in 8 until 16) lsb = (lsb shl 8) or (bytes[i].toLong() and 0xFF)
    return UUID(msb, lsb).toString()
  }

  fun timestampOf(uuid: String): Long = UUID.fromString(uuid).mostSignificantBits ushr 16
}

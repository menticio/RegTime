package com.regtime.data.db.entities

import androidx.room.ColumnInfo

/**
 * Columnas de sincronización comunes (ADR-002). Pendiente de subir ⇔ version > syncedVersion.
 * Toda escritura debe pasar por [touch] para incrementar la versión.
 */
data class SyncMeta(
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "version", defaultValue = "1") val version: Long = 1,
    @ColumnInfo(name = "synced_version", defaultValue = "0") val syncedVersion: Long = 0,
    @ColumnInfo(name = "deleted_at") val deletedAt: Long? = null,
) {
  fun touch(nowMs: Long) = copy(updatedAt = nowMs, version = version + 1)

  fun softDelete(nowMs: Long) = copy(updatedAt = nowMs, version = version + 1, deletedAt = nowMs)

  companion object {
    fun new(nowMs: Long) = SyncMeta(createdAt = nowMs, updatedAt = nowMs)
  }
}

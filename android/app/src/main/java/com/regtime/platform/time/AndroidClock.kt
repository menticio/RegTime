package com.regtime.platform.time

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import com.regtime.core.time.Clock
import java.time.ZoneId

class AndroidClock(context: Context) : Clock {
  private val resolver = context.applicationContext.contentResolver

  override fun nowWallMs(): Long = System.currentTimeMillis()

  override fun elapsedMs(): Long = SystemClock.elapsedRealtime()

  override fun bootCount(): Int = Settings.Global.getInt(resolver, Settings.Global.BOOT_COUNT, 0)

  override fun zone(): ZoneId = ZoneId.systemDefault()
}

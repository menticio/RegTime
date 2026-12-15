package com.regtime.platform.permissions

import android.Manifest
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.content.ComponentName
import android.content.Context
import android.os.PowerManager
import android.os.Process
import android.provider.Settings
import android.text.TextUtils

/** Lectura del estado de los permisos que la protección necesita (CU-12). */
object PermissionChecker {
  const val ACCESSIBILITY_SERVICE_CLASS = "com.regtime.platform.monitor.GuardAccessibilityService"

  fun accesibilidadHabilitada(ctx: Context): Boolean {
    val esperado = ComponentName(ctx.packageName, ACCESSIBILITY_SERVICE_CLASS)
    val habilitados =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
    val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(habilitados) }
    return splitter.any { ComponentName.unflattenFromString(it) == esperado }
  }

  fun sinOptimizacionBateria(ctx: Context): Boolean =
      (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)

  fun notificacionesPermitidas(ctx: Context): Boolean =
      (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).areNotificationsEnabled()

  fun ubicacionPrecisa(ctx: Context): Boolean =
      ctx.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

  /** Geocercas y SSID con la app en segundo plano (Fase 3). */
  fun ubicacionSegundoPlano(ctx: Context): Boolean =
      ctx.checkSelfPermission(Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

  /** Estadísticas de uso del SO (minutos en apps de ocio para CU-10). Se concede en Ajustes. */
  fun estadisticasUso(ctx: Context): Boolean {
    val ops = ctx.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    val modo = ops.unsafeCheckOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.packageName)
    return if (modo == AppOpsManager.MODE_DEFAULT) {
      ctx.checkCallingOrSelfPermission(Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
    } else modo == AppOpsManager.MODE_ALLOWED
  }
}

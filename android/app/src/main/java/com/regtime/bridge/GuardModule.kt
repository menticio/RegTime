package com.regtime.bridge

import android.annotation.SuppressLint
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import com.facebook.react.bridge.Arguments
import com.facebook.react.bridge.Promise
import com.facebook.react.bridge.ReactApplicationContext
import com.facebook.react.bridge.ReadableArray
import com.facebook.react.module.annotations.ReactModule
import com.regtime.bridge.specs.NativeGuardModuleSpec
import com.regtime.platform.diagnostics.SpikeStore

/**
 * Puente RN → Kotlin. Contrato: src/native/NativeGuardModule.ts.
 * Toda la lógica vive en Kotlin; este módulo solo traduce tipos.
 */
@ReactModule(name = GuardModule.NAME)
class GuardModule(private val reactContext: ReactApplicationContext) :
    NativeGuardModuleSpec(reactContext) {

  companion object {
    const val NAME = "GuardModule"
    /** Nombre de clase del servicio; se usa como string para no acoplar el puente a la plataforma. */
    const val ACCESSIBILITY_SERVICE_CLASS = "com.regtime.platform.monitor.GuardAccessibilityService"
  }

  override fun getName(): String = NAME

  override fun ping(): String = "pong"

  override fun getSpikeStatus(promise: Promise) {
    try {
      val ctx = reactContext.applicationContext
      val power = ctx.getSystemService(Context.POWER_SERVICE) as PowerManager
      val status = Arguments.createMap().apply {
        putBoolean("accessibilityEnabled", isAccessibilityServiceEnabled(ctx))
        putBoolean("serviceConnected", SpikeStore.isServiceConnected(ctx))
        putDouble("serviceConnectedAt", SpikeStore.serviceConnectedAt(ctx).toDouble())
        putBoolean("ignoringBatteryOptimizations", power.isIgnoringBatteryOptimizations(ctx.packageName))
        putArray("blockedPackages", Arguments.fromList(SpikeStore.blockedPackages(ctx).sorted()))
        putInt("sdkInt", Build.VERSION.SDK_INT)
        putString("manufacturer", Build.MANUFACTURER)
        putString("model", Build.MODEL)
      }
      promise.resolve(status)
    } catch (e: Exception) {
      promise.reject("E_ESTADO", e.message, e)
    }
  }

  override fun getLaunchableApps(promise: Promise) {
    try {
      val pm = reactContext.packageManager
      val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
      val apps = Arguments.createArray()
      pm.queryIntentActivities(intent, 0)
          .map { it.activityInfo.packageName to it.loadLabel(pm).toString() }
          .filter { (pkg, _) -> pkg != reactContext.packageName }
          .distinctBy { it.first }
          .sortedBy { it.second.lowercase() }
          .forEach { (pkg, label) ->
            apps.pushMap(Arguments.createMap().apply {
              putString("packageName", pkg)
              putString("label", label)
            })
          }
      promise.resolve(apps)
    } catch (e: Exception) {
      promise.reject("E_APPS", e.message, e)
    }
  }

  override fun setBlockedPackages(packages: ReadableArray) {
    val list = (0 until packages.size()).mapNotNull { packages.getString(it) }
    SpikeStore.setBlockedPackages(reactContext, list)
  }

  override fun getSpikeLog(limit: Double, promise: Promise) {
    try {
      val arr = Arguments.createArray()
      SpikeStore.read(reactContext, limit.toInt()).forEach { e ->
        arr.pushMap(Arguments.createMap().apply {
          putDouble("at", e.at.toDouble())
          putString("type", e.type)
          putString("packageName", e.packageName)
          putDouble("latencyMs", e.latencyMs.toDouble())
        })
      }
      promise.resolve(arr)
    } catch (e: Exception) {
      promise.reject("E_LOG", e.message, e)
    }
  }

  override fun clearSpikeLog() = SpikeStore.clear(reactContext)

  override fun openAccessibilitySettings() =
      startSettings(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))

  override fun openAppDetailsSettings() =
      startSettings(
          Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${reactContext.packageName}")))

  @SuppressLint("BatteryLife") // App personal por sideload (ADR-006): la exención es intencional.
  override fun requestIgnoreBatteryOptimizations() =
      startSettings(
          Intent(
              Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
              Uri.parse("package:${reactContext.packageName}")))

  private fun startSettings(intent: Intent) {
    reactContext.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
  }

  private fun isAccessibilityServiceEnabled(ctx: Context): Boolean {
    val expected = ComponentName(ctx.packageName, ACCESSIBILITY_SERVICE_CLASS)
    val enabled =
        Settings.Secure.getString(ctx.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            ?: return false
    val splitter = TextUtils.SimpleStringSplitter(':').apply { setString(enabled) }
    return splitter.any { ComponentName.unflattenFromString(it) == expected }
  }
}

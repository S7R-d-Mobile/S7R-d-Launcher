package com.s7rd.launcher

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.os.BatteryManager
import android.os.Environment
import android.os.Process
import android.os.StatFs
import java.io.File

data class MemInfo(val usedBytes: Long, val totalBytes: Long)
data class StorageInfo(val usedBytes: Long, val totalBytes: Long)
data class BatteryInfo(val percent: Int, val charging: Boolean, val tempC: Float)

/**
 * Speed-up and clean-up tools that a normal (non-root) app is allowed to do.
 * Android doesn't let any app wipe other apps' caches or force-stop them, so
 * "Deep clean" hands off to the phone's own storage cleaner.
 */
object DeviceCare {
    fun memory(ctx: Context): MemInfo {
        val am = ctx.getSystemService(ActivityManager::class.java)
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        return MemInfo(mi.totalMem - mi.availMem, mi.totalMem)
    }

    fun storage(): StorageInfo {
        val s = StatFs(Environment.getDataDirectory().path)
        return StorageInfo(s.totalBytes - s.availableBytes, s.totalBytes)
    }

    fun battery(ctx: Context): BatteryInfo {
        val i = ctx.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = i?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = i?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val status = i?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val temp = (i?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f
        return BatteryInfo(
            if (level >= 0) level * 100 / scale else 0,
            status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL,
            temp,
        )
    }

    /** Ends cached background processes of every installed app. Returns bytes of RAM freed. */
    suspend fun boost(ctx: Context): Long {
        val before = memory(ctx).usedBytes
        val am = ctx.getSystemService(ActivityManager::class.java)
        val la = ctx.getSystemService(LauncherApps::class.java)
        la.getActivityList(null, Process.myUserHandle())
            .map { it.componentName.packageName }
            .distinct()
            .filter { it != ctx.packageName }
            .forEach { runCatching { am.killBackgroundProcesses(it) } }
        System.gc()
        kotlinx.coroutines.delay(800)
        return (before - memory(ctx).usedBytes).coerceAtLeast(0)
    }

    /** Clears this launcher's own caches and temp files. Returns bytes freed. */
    fun clean(ctx: Context): Long =
        listOfNotNull(ctx.cacheDir, ctx.externalCacheDir, ctx.codeCacheDir).sumOf { dir ->
            dir.listFiles()?.sumOf { f -> sizeOf(f).also { f.deleteRecursively() } } ?: 0L
        }

    private fun sizeOf(f: File): Long = if (f.isDirectory) f.listFiles()?.sumOf { sizeOf(it) } ?: 0 else f.length()

    fun fmt(bytes: Long): String = when {
        bytes >= 1L shl 30 -> "%.1f GB".format(bytes / (1L shl 30).toDouble())
        bytes >= 1L shl 20 -> "%.0f MB".format(bytes / (1L shl 20).toDouble())
        bytes >= 1L shl 10 -> "%.0f KB".format(bytes / 1024.0)
        else -> "$bytes B"
    }
}

/** Live meters for the HUD: CPU (from core clock speeds), network rate, etc. */
object Meters {
    private var lastNet = -1L
    private var lastNetTime = 0L

    /** 0..1. Android hides /proc/stat from apps, so this uses current vs max CPU clock speed. */
    fun cpuLoad(): Float? = runCatching {
        val cpus = File("/sys/devices/system/cpu").listFiles { f -> f.name.matches(Regex("cpu\\d+")) }.orEmpty()
        val ratios = cpus.mapNotNull { c ->
            val cur = File(c, "cpufreq/scaling_cur_freq").takeIf { it.canRead() }?.readText()?.trim()?.toLongOrNull()
            val max = File(c, "cpufreq/cpuinfo_max_freq").takeIf { it.canRead() }?.readText()?.trim()?.toLongOrNull()
            if (cur != null && max != null && max > 0) cur.toFloat() / max else null
        }
        if (ratios.isEmpty()) null else ratios.average().toFloat().coerceIn(0f, 1f)
    }.getOrNull()

    /** Bytes per second across all networks since the last call. */
    fun netRate(): Long {
        val now = System.currentTimeMillis()
        val total = android.net.TrafficStats.getTotalRxBytes() + android.net.TrafficStats.getTotalTxBytes()
        val rate = if (lastNet < 0 || total < 0) 0L else ((total - lastNet) * 1000 / (now - lastNetTime).coerceAtLeast(1))
        lastNet = total; lastNetTime = now
        return rate.coerceAtLeast(0)
    }
}

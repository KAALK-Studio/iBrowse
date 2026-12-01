package com.example.home

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Process
import android.os.SystemClock
import java.io.File
import kotlin.math.roundToInt

data class SystemTelemetrySnapshot(
    val appUsedRamMb: Int = 0,
    val appMaxRamMb: Int = 0,
    val systemUsedRamMb: Int = 0,
    val systemTotalRamMb: Int = 0,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val batteryTempC: Float = 0f,
    val cpuLoadPercent: Int = 0,
    val cpuCores: Int = Runtime.getRuntime().availableProcessors().coerceAtLeast(1),
    val cpuFreqMhz: Int = 0
)

object DeviceTelemetryReader {

    private var lastWallMs: Long = 0L
    private var lastProcessCpuMs: Long = 0L

    fun read(context: Context): SystemTelemetrySnapshot {
        val runtime = Runtime.getRuntime()
        val appUsedMb = ((runtime.totalMemory() - runtime.freeMemory()) / (1024L * 1024L)).toInt().coerceAtLeast(1)
        val appMaxMb = (runtime.maxMemory() / (1024L * 1024L)).toInt().coerceAtLeast(appUsedMb)

        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        var sysUsedMb = 0
        var sysTotalMb = 0
        if (am != null) {
            am.getMemoryInfo(memInfo)
            sysTotalMb = (memInfo.totalMem / (1024L * 1024L)).toInt().coerceAtLeast(1)
            val availMb = (memInfo.availMem / (1024L * 1024L)).toInt()
            sysUsedMb = (sysTotalMb - availMb).coerceIn(0, sysTotalMb)
        }

        val batteryIntent = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()

        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPercent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).roundToInt().coerceIn(0, 100)
        } else {
            val bm = context.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            (bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 100).coerceIn(0, 100)
        }

        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL
        val tempTenths = batteryIntent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0
        val batteryTempC = tempTenths / 10f

        val cores = runtime.availableProcessors().coerceAtLeast(1)
        val (curKhz, maxKhz) = readCpuFrequencyKhz(cores)
        val cpuFreqMhz = if (curKhz > 0) curKhz / 1000 else 0

        val cpuLoad = estimateCpuLoadPercent(cores, curKhz, maxKhz)

        return SystemTelemetrySnapshot(
            appUsedRamMb = appUsedMb,
            appMaxRamMb = appMaxMb,
            systemUsedRamMb = sysUsedMb,
            systemTotalRamMb = sysTotalMb,
            batteryPercent = batteryPercent,
            isCharging = isCharging,
            batteryTempC = batteryTempC,
            cpuLoadPercent = cpuLoad,
            cpuCores = cores,
            cpuFreqMhz = cpuFreqMhz
        )
    }

    private fun readCpuFrequencyKhz(cores: Int): Pair<Int, Int> {
        var curSum = 0L
        var maxSum = 0L
        var count = 0
        for (i in 0 until cores.coerceAtMost(16)) {
            val curFile = File("/sys/devices/system/cpu/cpu$i/cpufreq/scaling_cur_freq")
            val maxFile = File("/sys/devices/system/cpu/cpu$i/cpufreq/cpuinfo_max_freq")
            val cur = runCatching { curFile.takeIf { it.canRead() }?.readText()?.trim()?.toIntOrNull() }.getOrNull()
            val max = runCatching { maxFile.takeIf { it.canRead() }?.readText()?.trim()?.toIntOrNull() }.getOrNull()
            if (cur != null && cur > 0) {
                curSum += cur
                if (max != null && max > 0) maxSum += max
                count++
            }
        }
        return if (count > 0) {
            (curSum / count).toInt() to (if (maxSum > 0) (maxSum / count).toInt() else 0)
        } else {
            0 to 0
        }
    }

    private fun estimateCpuLoadPercent(cores: Int, curKhz: Int, maxKhz: Int): Int {
        val nowWall = SystemClock.elapsedRealtime()
        val nowCpu = Process.getElapsedCpuTime()
        var processRatio = -1
        if (lastWallMs > 0L && nowWall > lastWallMs) {
            val deltaWall = (nowWall - lastWallMs).coerceAtLeast(1L)
            val deltaCpu = (nowCpu - lastProcessCpuMs).coerceAtLeast(0L)
            processRatio = ((deltaCpu.toDouble() / (deltaWall.toDouble() * cores)) * 100.0)
                .roundToInt()
                .coerceIn(1, 100)
        }
        lastWallMs = nowWall
        lastProcessCpuMs = nowCpu

        if (curKhz > 0 && maxKhz > 0) {
            val freqRatio = ((curKhz.toDouble() / maxKhz.toDouble()) * 100.0).roundToInt().coerceIn(5, 100)
            return if (processRatio > 0) {
                ((freqRatio * 0.6) + (processRatio * 0.4)).roundToInt().coerceIn(1, 100)
            } else {
                freqRatio
            }
        }
        return processRatio.coerceAtLeast(4)
    }
}

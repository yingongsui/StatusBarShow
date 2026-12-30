package com.yin.statusbarshow

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.role.RoleManager
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Context.MODE_PRIVATE
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.edit
import androidx.core.graphics.createBitmap
import androidx.core.graphics.drawable.IconCompat
import androidx.core.net.toUri
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.roundToInt

@Volatile var screenstate: Boolean = true
@Volatile var netsamplingtime: Long = 1000L
@Volatile var cmsamplingtime: Long = 1500L
@Volatile var cpucorecount: Int = 0

val memstate = mutableStateListOf(0, 0)
val memusage = mutableIntStateOf(0)
val cpuusage = mutableStateListOf<SnapshotStateList<Int>>()
val totalcpuusage = mutableStateListOf(0, 0)
val netspeedRx = mutableFloatStateOf(0f)
val netspeedTx = mutableFloatStateOf(0f)

@Volatile var CPUNotiType: Int = 0
@Volatile var MEMNotiType: Int = 1

@Volatile var CMNotiState: Boolean = false
@Volatile var NETNotiState: Boolean = false
@Volatile var NetFloatingState: Boolean = false
@Volatile var CMFloatingState: Boolean = false
@Volatile var LinkOpenerState: Boolean = false
val CPUDrawState = mutableStateListOf<Boolean>()

val appThemeMode = mutableIntStateOf(0)       // 0 = Dark, 1 = Light
val appCurveColor1 = mutableIntStateOf(0)
val appCurveColor2 = mutableIntStateOf(1)
val floatingSizeIndex = mutableIntStateOf(0)

object AppState {
    @Volatile private var initialized = false

    @Synchronized
    fun ensureInitialized(context: Context) {
        if (initialized) return
        val appContext = context.applicationContext
        LogUtils.enableLog = (appContext.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0

        val powerManager = appContext.getSystemService(Context.POWER_SERVICE) as? PowerManager
        powerManager?.let { screenstate = it.isInteractive }

        val prefs = appContext.getSharedPreferences("MyPrefs", MODE_PRIVATE)
        if (!prefs.getBoolean("PrefState", false)) {
            MyFunction.getSysInfo(appContext)
        }

        cpucorecount = prefs.getInt("CPUCoreNumber", 0)
        netsamplingtime = prefs.getLong("NETSamplingTime", 1000L)
        cmsamplingtime = prefs.getLong("CMSamplingTime", 1500L)
        CPUNotiType = prefs.getInt("CPUNotiType", 0)
        MEMNotiType = prefs.getInt("MEMNotiType", 1)
        CMNotiState = prefs.getBoolean("CMNotiState", false)
        NETNotiState = prefs.getBoolean("NETNotiState", false)
        NetFloatingState = prefs.getBoolean("NetFloatingState", false)
        CMFloatingState = prefs.getBoolean("CMFloatingState", false)
        LinkOpenerState = prefs.getBoolean("LinkOpenerState", false)
        MyFunction.syncLinkOpenerComponent(appContext, LinkOpenerState)

        appThemeMode.intValue = prefs.getInt("AppThemeMode", 0)
        appCurveColor1.intValue = prefs.getInt("AppCurveColor", 0)
        appCurveColor2.intValue = prefs.getInt("AppCurveColor2", 1)
        floatingSizeIndex.intValue = prefs.getInt("FloatingSizeIndex", 0)

        val requiredSize = cpucorecount + 1
        if (cpuusage.size != requiredSize) {
            cpuusage.clear()
            repeat(requiredSize) {
                cpuusage.add(mutableStateListOf(0, 0))
            }
        }
        if (CPUDrawState.size != requiredSize) {
            CPUDrawState.clear()
            for (index in 0 until requiredSize) {
                CPUDrawState.add(prefs.getBoolean("CPU${index}DrawState", true))
            }
        }

        initialized = true
    }
}

class ScreenStateApp : Application() {
    override fun onCreate() {
        super.onCreate()
        AppState.ensureInitialized(this)

        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_SCREEN_OFF)
        }
        registerReceiver(
            object : BroadcastReceiver() {
                override fun onReceive(context: Context?, intent: Intent?) {
                    screenstate = when (intent?.action) {
                        Intent.ACTION_SCREEN_ON -> true
                        Intent.ACTION_SCREEN_OFF -> false
                        else -> screenstate
                    }
                    LogUtils.d("ScreenStateReceiver", "Screen state changed: $screenstate")
                }
            },
            filter,
        )
    }
}

object MyFunction {

    private class RenderScratch {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD)
            textSize = 100f
        }
        val path = Path()
        val bounds = RectF()
        val refBounds = RectF()
        val dstRect = RectF()
        val matrix = Matrix()
    }

    private val renderScratch = ThreadLocal.withInitial { RenderScratch() }
    private val refBoundsCache = ConcurrentHashMap<String, RectF>()

    private class CoreSysFiles(cpuIndex: Int) {
        val rootPath = "/sys/devices/system/cpu/cpu$cpuIndex"
        val onlineFile = File("$rootPath/online")
        val maxFreqFile = File("$rootPath/cpufreq/cpuinfo_max_freq")
        val timeInStateFile = File("$rootPath/cpufreq/stats/time_in_state")
        val idleDir = File("$rootPath/cpuidle")
        @Volatile var idleTimeFiles: Array<File>? = null
        @Volatile var hasKnownIdleDir: Boolean = false
        @Volatile private var cachedPolicyKey: String? = null

        fun resolvePolicyKey(): String {
            cachedPolicyKey?.let { return it }
            val resolved = try {
                File("$rootPath/cpufreq").canonicalPath
            } catch (_: Exception) {
                rootPath
            }
            if (timeInStateFile.exists()) {
                cachedPolicyKey = resolved
            }
            return resolved
        }

        fun resolveIdleFiles(): Array<File> {
            idleTimeFiles?.let { if (it.isNotEmpty()) return it }
            if (idleDir.exists()) {
                hasKnownIdleDir = true
            }
            val discovered = ArrayList<File>(6)

            // Prefer listing cpuidle/ so non-contiguous state indices are not missed.
            val stateDirs = try {
                idleDir.listFiles()
            } catch (_: Exception) {
                null
            }
            if (stateDirs != null) {
                val indexed = ArrayList<Pair<Int, File>>(stateDirs.size)
                for (entry in stateDirs) {
                    val name = entry.name
                    if (name.startsWith("state")) {
                        val idx = name.substring(5).toIntOrNull() ?: continue
                        val timeFile = File(entry, "time")
                        if (timeFile.exists()) {
                            indexed.add(idx to timeFile)
                        }
                    }
                }
                indexed.sortBy { it.first }
                for ((_, file) in indexed) {
                    discovered.add(file)
                }
            } else {
                // Fallback when SELinux blocks directory listing but allows direct open.
                var j = 0
                while (true) {
                    val file = File("$rootPath/cpuidle/state$j/time")
                    if (file.exists()) {
                        discovered.add(file)
                        j++
                    } else {
                        break
                    }
                }
            }

            val arr = discovered.toTypedArray()
            if (arr.isNotEmpty()) {
                idleTimeFiles = arr
                hasKnownIdleDir = true
            }
            return arr
        }
    }

    private data class CoreFreqSample(
        val freqsKHz: LongArray,
        val timesMs: LongArray,
    )

    private data class ProcStatCore(
        val total: Long,
        val idle: Long,
    )

    class CpuUsageSampler(
        private val context: Context,
        private val coreCount: Int,
        initialMaxFreqs: LongArray,
    ) {
        private val prefs = context.getSharedPreferences("MyPrefs", MODE_PRIVATE)
        private val maxFreqs = LongArray(coreCount) { i ->
            initialMaxFreqs.getOrElse(i) { 0L }.coerceAtLeast(1L)
        }
        private val prevIdleMs = LongArray(coreCount) { -1L }
        private val prevIdleElapsedMs = LongArray(coreCount) { -1L }
        private val prevFreqSamples = arrayOfNulls<CoreFreqSample>(coreCount)
        private val prevFreqElapsedMs = LongArray(coreCount) { -1L }
        private val prevProcStat = arrayOfNulls<ProcStatCore>(coreCount)
        private val lastFreqUsage = DoubleArray(coreCount)
        private val lastTimeUsage = DoubleArray(coreCount)
        private var deltaScratch = LongArray(32)
        private val freqSampleCache = HashMap<String, CoreFreqSample?>(4)
        private var procStatBlocked = false
        private var warnedMissingCpuidle = false

        val totalFreqUsage: Int
            get() = computeWeightedTotal()

        val totalTimeUsage: Int
            get() = computeAverageTotal()

        fun coreFreqUsage(index: Int): Int =
            lastFreqUsage.getOrElse(index) { 0.0 }.roundToInt().coerceIn(0, 100)

        fun coreTimeUsage(index: Int): Int =
            lastTimeUsage.getOrElse(index) { 0.0 }.roundToInt().coerceIn(0, 100)

        fun reset() {
            for (i in 0 until coreCount) {
                clearCoreBaseline(i)
                lastFreqUsage[i] = 0.0
                lastTimeUsage[i] = 0.0
            }
            procStatBlocked = false
        }

        private fun clearCoreBaseline(i: Int) {
            prevIdleMs[i] = -1L
            prevIdleElapsedMs[i] = -1L
            prevFreqSamples[i] = null
            prevFreqElapsedMs[i] = -1L
            prevProcStat[i] = null
        }

        fun sample() {
            freqSampleCache.clear()
            val procStats = if (!procStatBlocked) readProcStatPerCore() else null
            for (i in 0 until coreCount) {
                sampleCore(i, procStats?.get(i))
            }
        }

        private fun sampleCore(i: Int, procStatCore: ProcStatCore?) {
            val coreFiles = coreFilesCache.getOrPut(i) { CoreSysFiles(i) }

            // Check online state (cpu0 typically has no online file and is always online).
            val onlineLine = if (coreFiles.onlineFile.exists()) {
                readFirstLineOrNull(coreFiles.onlineFile)
            } else {
                null
            }
            if (onlineLine != null && onlineLine.trim() == "0") {
                lastFreqUsage[i] = 0.0
                lastTimeUsage[i] = 0.0
                clearCoreBaseline(i)
                return
            }

            // Lazy-retry maxFreq if it was still a placeholder (<= 1L).
            if (maxFreqs[i] <= 1L) {
                val parsedMaxFreq = readFirstLineOrNull(coreFiles.maxFreqFile)?.let(::parseFirstLongOrNull)
                if (parsedMaxFreq != null && parsedMaxFreq > 1L) {
                    maxFreqs[i] = parsedMaxFreq
                    prefs.edit { putLong("CPU${i}MaxFreq", parsedMaxFreq) }
                }
            }
            val maxFreq = maxFreqs[i]
            val hasValidMaxFreq = maxFreq > 1L

            // Read cpuidle states strictly: if any state fails to read, invalidate this frame.
            val idleFiles = coreFiles.resolveIdleFiles()
            val hasCpuidle = coreFiles.hasKnownIdleDir || idleFiles.isNotEmpty()
            var hasIdleData = false
            var currIdleMs = 0L
            if (idleFiles.isNotEmpty()) {
                var totalIdleUs = 0L
                var allOk = true
                for (idleFile in idleFiles) {
                    val stateUs = readFirstLineOrNull(idleFile)?.let(::parseFirstLongOrNull)
                    if (stateUs == null || stateUs < 0L) {
                        allOk = false
                        break
                    }
                    totalIdleUs += stateUs
                }
                if (allOk) {
                    currIdleMs = totalIdleUs / 1000L
                    hasIdleData = true
                }
            }

            // Read time_in_state only when we have a real maxFreq (> 1L), cached per policy per frame.
            val currFreqSample = if (hasValidMaxFreq) {
                val policyKey = coreFiles.resolvePolicyKey()
                if (freqSampleCache.containsKey(policyKey)) {
                    freqSampleCache[policyKey]
                } else {
                    readTimeInStateSample(coreFiles.timeInStateFile).also {
                        freqSampleCache[policyKey] = it
                    }
                }
            } else {
                null
            }
            val hasFreqData = hasValidMaxFreq && (currFreqSample != null)
            val nowMs = SystemClock.elapsedRealtime()

            // Algorithm A: Time-Occupied (non-normalized usage) using monotonic wall time ΔT.
            var idleDeltaT = -1L
            var deltaTIdle = 0L
            var deltaTActive = 0L
            var hasIdleInterval = false

            if (hasIdleData) {
                val pIdle = prevIdleMs[i]
                val pElapsed = prevIdleElapsedMs[i]
                if (pElapsed >= 0L && pIdle >= 0L && currIdleMs >= pIdle) {
                    val deltaT = nowMs - pElapsed
                    if (deltaT > 0L) {
                        deltaTIdle = (currIdleMs - pIdle).coerceIn(0L, deltaT)
                        deltaTActive = deltaT - deltaTIdle
                        idleDeltaT = deltaT
                        hasIdleInterval = true
                        lastTimeUsage[i] = ((deltaTActive.toDouble() * 100.0) / deltaT.toDouble())
                            .coerceIn(0.0, 100.0)
                        prevIdleMs[i] = currIdleMs
                        prevIdleElapsedMs[i] = nowMs
                    }
                    // When deltaT <= 0L, keep previous value and baseline.
                } else {
                    // First sample or counter reset: establish baseline without overwriting last value.
                    prevIdleMs[i] = currIdleMs
                    prevIdleElapsedMs[i] = nowMs
                }
            } else if (hasCpuidle) {
                // Partial/transient cpuidle read failure: hold previous value and keep baseline untouched.
            } else {
                // Device genuinely exposes no cpuidle for this core: try /proc/stat fallback; never fake 100%.
                if (!warnedMissingCpuidle) {
                    warnedMissingCpuidle = true
                    LogUtils.d("CpuUsageSampler", "No readable cpuidle stats for cpu$i; falling back if available")
                }
                if (procStatCore != null) {
                    val prev = prevProcStat[i]
                    if (prev != null) {
                        val totalDelta = procStatCore.total - prev.total
                        val idleDelta = procStatCore.idle - prev.idle
                        if (totalDelta > 0L && idleDelta >= 0L) {
                            val activeDelta = (totalDelta - idleDelta).coerceIn(0L, totalDelta)
                            lastTimeUsage[i] = ((activeDelta.toDouble() * 100.0) / totalDelta.toDouble())
                                .coerceIn(0.0, 100.0)
                        }
                    }
                    prevProcStat[i] = procStatCore
                } else {
                    lastTimeUsage[i] = 0.0
                }
            }

            // Algorithm B: Frequency-Weighted (normalized usage) with lowest-frequency-first idle deduction.
            if (hasFreqData) {
                val curr = currFreqSample
                if (hasCpuidle && !hasIdleData) {
                    // Linked protection: hold previous normalized usage instead of assuming idle = 0.
                    return
                }
                val prev = prevFreqSamples[i]
                val pFreqElapsed = prevFreqElapsedMs[i]
                if (prev != null && pFreqElapsed >= 0L) {
                    val freqDeltaT = nowMs - pFreqElapsed
                    if (freqDeltaT > 0L) {
                        val currCount = curr.freqsKHz.size
                        if (deltaScratch.size < currCount) {
                            deltaScratch = LongArray(currCount)
                        }
                        val prevCount = prev.freqsKHz.size
                        var pi = 0
                        var deltaTFreq = 0L
                        var monotonic = true
                        for (ci in 0 until currCount) {
                            val f = curr.freqsKHz[ci]
                            val ct = curr.timesMs[ci]
                            while (pi < prevCount && prev.freqsKHz[pi] < f) pi++
                            val pt = if (pi < prevCount && prev.freqsKHz[pi] == f) {
                                prev.timesMs[pi].also { pi++ }
                            } else {
                                0L
                            }
                            val d = ct - pt
                            if (d < 0L) {
                                monotonic = false
                                break
                            }
                            deltaScratch[ci] = d
                            deltaTFreq += d
                        }

                        if (!monotonic) {
                            // Counter reset: re-baseline without polluting current reading.
                            prevFreqSamples[i] = curr
                            prevFreqElapsedMs[i] = nowMs
                            return
                        }

                        if (hasCpuidle && hasIdleInterval && deltaTIdle == 0L &&
                            isFrozenAtMinFreq(curr, deltaScratch, deltaTFreq)
                        ) {
                            // Unexited deep C-state: cpuidle/state*/time only updates on C-state exit.
                            // Avoid falsely reporting 100% while the core stays asleep at its effective min freq.
                            deltaTIdle = idleDeltaT
                            deltaTActive = 0L
                            lastTimeUsage[i] = 0.0
                            lastFreqUsage[i] = 0.0
                        } else if (deltaTFreq <= 0L) {
                            lastFreqUsage[i] = 0.0
                        } else if (hasCpuidle && hasIdleInterval) {
                            val denomMs = maxOf(deltaTFreq, maxOf(idleDeltaT, freqDeltaT))
                            var remainingIdle = (deltaTFreq - deltaTActive).coerceIn(0L, deltaTIdle)
                            var weightedWork = 0.0
                            for (ci in 0 until currCount) {
                                val dtK = deltaScratch[ci]
                                val idleK = minOf(dtK, remainingIdle)
                                val activeK = dtK - idleK
                                remainingIdle -= idleK
                                if (activeK > 0L) {
                                    weightedWork += curr.freqsKHz[ci].toDouble() * activeK.toDouble()
                                }
                            }
                            val maxActiveWork = maxFreq.toDouble() * deltaTActive.toDouble()
                            val clampedWork = weightedWork.coerceIn(0.0, maxActiveWork)
                            val denom = maxFreq.toDouble() * denomMs.toDouble()
                            lastFreqUsage[i] = if (denom > 0.0) {
                                ((clampedWork * 100.0) / denom).coerceIn(0.0, 100.0)
                            } else {
                                0.0
                            }
                        } else if (!hasCpuidle) {
                            // No cpuidle on device: pure time_in_state weighted usage.
                            val denomMs = maxOf(deltaTFreq, freqDeltaT)
                            var weightedWork = 0.0
                            for (ci in 0 until currCount) {
                                weightedWork += curr.freqsKHz[ci].toDouble() * deltaScratch[ci].toDouble()
                            }
                            val denom = maxFreq.toDouble() * denomMs.toDouble()
                            lastFreqUsage[i] = if (denom > 0.0) {
                                ((weightedWork * 100.0) / denom).coerceIn(0.0, 100.0)
                            } else {
                                0.0
                            }
                        }

                        prevFreqSamples[i] = curr
                        prevFreqElapsedMs[i] = nowMs
                    }
                } else {
                    prevFreqSamples[i] = curr
                    prevFreqElapsedMs[i] = nowMs
                }
            }
        }

        private fun readProcStatPerCore(): Map<Int, ProcStatCore>? {
            return try {
                val map = HashMap<Int, ProcStatCore>(coreCount)
                File("/proc/stat").bufferedReader().use { reader ->
                    var line = reader.readLine()
                    while (line != null) {
                        if (line.startsWith("cpu") && line.length > 3 && isAsciiDigit(line[3])) {
                            val parts = line.trim().split(Regex("\\s+"))
                            val coreIdx = parts[0].substring(3).toIntOrNull()
                            if (coreIdx != null && parts.size >= 5) {
                                var total = 0L
                                for (k in 1 until parts.size) {
                                    total += parts[k].toLongOrNull() ?: 0L
                                }
                                val idle = (parts[4].toLongOrNull() ?: 0L) + (parts.getOrNull(5)?.toLongOrNull() ?: 0L)
                                map[coreIdx] = ProcStatCore(total, idle)
                            }
                        }
                        line = reader.readLine()
                    }
                }
                if (map.isEmpty()) {
                    procStatBlocked = true
                    null
                } else {
                    map
                }
            } catch (_: Exception) {
                procStatBlocked = true
                null
            }
        }

        private fun isFrozenAtMinFreq(
            curr: CoreFreqSample,
            deltas: LongArray,
            deltaTFreq: Long,
        ): Boolean {
            if (deltaTFreq <= 0L) return true
            var effectiveMinFreq = -1L
            var nonMinFreqMs = 0L
            val count = curr.freqsKHz.size
            for (ci in 0 until count) {
                if (effectiveMinFreq < 0L) {
                    if (curr.timesMs[ci] > 0L) {
                        effectiveMinFreq = curr.freqsKHz[ci]
                    }
                } else {
                    nonMinFreqMs += deltas[ci]
                }
            }
            return effectiveMinFreq > 0L && (nonMinFreqMs * 100L) <= (deltaTFreq * 5L)
        }

        private fun computeWeightedTotal(): Int {
            var totalWeight = 0.0
            var weightedSum = 0.0
            for (i in 0 until coreCount) {
                val maxF = maxFreqs[i]
                if (maxF > 1L) {
                    val w = maxF.toDouble()
                    totalWeight += w
                    weightedSum += lastFreqUsage[i] * w
                }
            }
            if (totalWeight > 0.0) {
                return (weightedSum / totalWeight).roundToInt().coerceIn(0, 100)
            }
            return computeAverageFrom(lastFreqUsage)
        }

        private fun computeAverageTotal(): Int = computeAverageFrom(lastTimeUsage)

        private fun computeAverageFrom(values: DoubleArray): Int {
            if (coreCount <= 0) return 0
            var sum = 0.0
            for (i in 0 until coreCount) {
                sum += values[i]
            }
            return (sum / coreCount.toDouble()).roundToInt().coerceIn(0, 100)
        }
    }

    private val coreFilesCache = ConcurrentHashMap<Int, CoreSysFiles>()
    private val memInfoFile = File("/proc/meminfo")

    fun createContentPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun ensureSilentChannel(
        notificationManager: NotificationManager?,
        channelId: String,
        channelName: String,
    ) {
        val channel = NotificationChannel(
            channelId,
            channelName,
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            setSound(null, null)
            enableVibration(false)
            enableLights(false)
            setShowBadge(false)
        }
        notificationManager?.createNotificationChannel(channel)
    }

    fun startMonitorForeground(service: Service, id: Int, notification: Notification) {
        val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(service, id, notification, fgsType)
    }

    fun buildStatusNotification(
        context: Context,
        channelId: String,
        iconValues: Array<String>,
        refText: String,
        title: String,
        contentText: String,
        pendingIntent: PendingIntent,
        baseWhen: Long,
    ): Notification {
        val bitmap = createBitmapFromString(iconValues, 0.6f, refText = refText)
        return NotificationCompat.Builder(context, channelId)
            .setSmallIcon(IconCompat.createWithBitmap(bitmap))
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(pendingIntent)
            .setWhen(baseWhen)
            .setShowWhen(false)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(Notification.CATEGORY_STATUS)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setSilent(true)
            .build()
    }

    fun createBitmapFromString(
        stateValue: Array<String>,
        size: Float,
        px: Int = 96,
        refText: String? = null,
    ): Bitmap {
        val bitmap = createBitmap(px, px, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val scratch = renderScratch.get()!!

        val gap = px * 0.06f
        val h1 = (px - gap) * size

        scratch.dstRect.apply {
            left = 0f
            top = 0f
            right = px.toFloat()
            bottom = h1
        }
        drawFitted(canvas, scratch, stateValue[0], scratch.dstRect, refText = refText)

        scratch.dstRect.apply {
            left = 0f
            top = h1 + gap
            right = px.toFloat()
            bottom = px.toFloat()
        }
        drawFitted(canvas, scratch, stateValue[1], scratch.dstRect)
        return bitmap
    }

    /** 把文字按笔画真实边界画进 dst：高度铺满；太宽就横向压缩，太窄就居中（最多横向拉宽 maxStretch 倍） */
    private fun drawFitted(
        canvas: Canvas,
        scratch: RenderScratch,
        text: String,
        dst: RectF,
        refText: String? = null,
        maxStretch: Float = 1.2f,
    ) {
        if (text.isEmpty()) return
        val paint = scratch.paint
        val path = scratch.path
        val b = scratch.bounds

        path.reset()
        paint.getTextPath(text, 0, text.length, 0f, 0f, path)
        path.computeBounds(b, true)
        if (b.height() <= 0f) return

        val refB: RectF = if (refText != null) {
            refBoundsCache.getOrPut(refText) {
                val tmpPath = Path()
                paint.getTextPath(refText, 0, refText.length, 0f, 0f, tmpPath)
                RectF().also { tmpPath.computeBounds(it, true) }
            }
        } else {
            scratch.refBounds.apply { set(b) }
        }

        if ((refB.width() <= 0f) || (refB.height() <= 0f)) return

        val sy = dst.height() / refB.height()
        val sx = minOf(dst.width() / refB.width(), sy * maxStretch)
        val m = scratch.matrix.apply {
            reset()
            postTranslate(-b.left, -b.top)
            postScale(sx, sy)
            postTranslate(dst.left + ((dst.width() - (b.width() * sx)) / 2f), dst.top)
        }
        path.transform(m)
        canvas.drawPath(path, paint)
    }

    fun readMemStatus() {
        var totalKb = 0
        var availKb = 0
        var foundMask = 0
        try {
            memInfoFile.bufferedReader().use { reader ->
                var line = reader.readLine()
                while ((line != null) && (foundMask != 3)) {
                    if (line.startsWith("MemTotal:")) {
                        totalKb = parseFirstLong(line).toInt()
                        foundMask = foundMask or 1
                    } else if (line.startsWith("MemAvailable:")) {
                        availKb = parseFirstLong(line).toInt()
                        foundMask = foundMask or 2
                    }
                    line = reader.readLine()
                }
            }
            if (totalKb > 0) {
                val usagePercent = (100 - ((availKb * 100L) / totalKb)).toInt().coerceIn(0, 100)
                Snapshot.withMutableSnapshot {
                    memstate[0] = totalKb
                    memstate[1] = availKb
                    memusage.intValue = usagePercent
                }
            }
        } catch (e: Exception) {
            LogUtils.e("MyFunction", "Failed to read /proc/meminfo", e)
        }
    }

    private fun isAsciiDigit(c: Char): Boolean = (c >= '0') && (c <= '9')

    private fun parseFirstLong(line: String): Long = parseFirstLongOrNull(line) ?: 0L

    private fun parseFirstLongOrNull(line: String): Long? {
        val len = line.length
        var i = 0
        while ((i < len) && !isAsciiDigit(line[i])) {
            if (line[i] == '-' && (i + 1) < len && isAsciiDigit(line[i + 1])) return null
            i++
        }
        if (i >= len) return null
        var value = 0L
        while (i < len) {
            val c = line[i]
            if (isAsciiDigit(c)) {
                value = (value * 10L) + (c - '0')
                i++
            } else {
                break
            }
        }
        return value
    }

    private fun readTimeInStateSample(file: File): CoreFreqSample? {
        return try {
            if (!file.exists() || !file.canRead()) return null
            val entries = ArrayList<Pair<Long, Long>>(32)
            file.bufferedReader().use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    if (!isBlankLine(line)) {
                        val pair = parseTimeInStateLineStrict(line) ?: return null
                        entries.add(pair)
                    }
                    line = reader.readLine()
                }
            }
            if (entries.isEmpty()) return null
            entries.sortBy { it.first }
            val freqs = LongArray(entries.size)
            val times = LongArray(entries.size)
            for (i in entries.indices) {
                freqs[i] = entries[i].first
                times[i] = entries[i].second
            }
            CoreFreqSample(freqs, times)
        } catch (_: Exception) {
            null
        }
    }

    private fun isBlankLine(line: String): Boolean {
        for (i in line.indices) {
            if (line[i] > ' ') return false
        }
        return true
    }

    private fun parseTimeInStateLineStrict(line: String): Pair<Long, Long>? {
        val len = line.length
        var i = 0
        while (i < len && line[i] <= ' ') i++
        if (i >= len || !isAsciiDigit(line[i])) return null
        var freq = 0L
        while (i < len && isAsciiDigit(line[i])) {
            freq = (freq * 10L) + (line[i] - '0')
            i++
        }
        if (i >= len || line[i] > ' ') return null
        while (i < len && line[i] <= ' ') i++
        if (i >= len || !isAsciiDigit(line[i])) return null
        var ticks = 0L
        while (i < len && isAsciiDigit(line[i])) {
            ticks = (ticks * 10L) + (line[i] - '0')
            i++
        }
        if (i < len && line[i] > ' ') return null
        if (freq <= 0L || ticks < 0L) return null
        return freq to (ticks * 10L)
    }

    private fun readFirstLineOrNull(file: File): String? =
        try {
            file.bufferedReader().use { it.readLine() }
        } catch (_: Exception) {
            null
        }

    fun getSysInfo(context: Context) {
        val prefs = context.getSharedPreferences("MyPrefs", MODE_PRIVATE)
        val dataMap = mutableMapOf<String, String>()
        val longMap = mutableMapOf<String, Long>()

        try {
            var currentProcessor = -1
            File("/proc/cpuinfo").useLines { lines ->
                lines.forEach { line ->
                    val colonIdx = line.indexOf(':')
                    if (colonIdx <= 0) return@forEach
                    val key = line.substring(0, colonIdx).trim()
                    val value = line.substring(colonIdx + 1).trim()

                    if (key.contains("processor")) {
                        currentProcessor = value.toIntOrNull() ?: 0
                        cpucorecount = maxOf(cpucorecount, currentProcessor)

                        val maxFreqFile = File("/sys/devices/system/cpu/cpu$currentProcessor/cpufreq/cpuinfo_max_freq")
                        longMap["CPU${currentProcessor}MaxFreq"] = parseFirstLong(readFirstLineOrNull(maxFreqFile).orEmpty())
                    }

                    if ((currentProcessor != -1) &&
                        (key.contains("implementer") || key.contains("architecture") ||
                            key.contains("variant") || key.contains("part"))
                    ) {
                        val currentVal = dataMap["CPU$currentProcessor"].orEmpty()
                        dataMap["CPU$currentProcessor"] = "$currentVal$value;"
                    }
                }
            }

            memInfoFile.useLines { lines ->
                lines.firstOrNull { it.startsWith("MemTotal") }
            }?.let { memTotalLine ->
                val colonIdx = memTotalLine.indexOf(':')
                if (colonIdx >= 0) {
                    dataMap["TotalMemory"] = memTotalLine.substring(colonIdx + 1).trim()
                }
            }

            prefs.edit {
                putBoolean("PrefState", true)
                putInt("CPUCoreNumber", cpucorecount)
                dataMap.forEach { (k, v) -> putString(k, v) }
                longMap.forEach { (k, v) -> putLong(k, v) }
            }
        } catch (e: Exception) {
            LogUtils.e("MyFunction", "Failed to read system info", e)
        }
    }

    fun getCPUArch(info: String): String {
        return when {
            info.contains("0xd85", ignoreCase = true) -> "Cortex-X925 ARMv9.4-A"
            info.contains("0xd84", ignoreCase = true) -> "Cortex-A725 ARMv9.2-A"
            info.contains("0xd82", ignoreCase = true) -> "Cortex-X4 ARMv9.2-A"
            info.contains("0xc05", ignoreCase = true) -> "Cortex-A5 ARMv7-A"
            info.contains("0xc07", ignoreCase = true) -> "Cortex-A7 ARMv7-A"
            info.contains("0xc08", ignoreCase = true) -> "Cortex-A8 ARMv7-A"
            info.contains("0xc09", ignoreCase = true) -> "Cortex-A9 ARMv7-A"
            info.contains("0xc0d", ignoreCase = true) -> "Cortex-A12 ARMv7-A"
            info.contains("0xc0e", ignoreCase = true) -> "Cortex-A17 ARMv7-A"
            info.contains("0xc0f", ignoreCase = true) -> "Cortex-A15 ARMv7-A"
            info.contains("0xd01", ignoreCase = true) -> "Cortex-A32 ARMv8-A (32-bit)"
            info.contains("0xd02", ignoreCase = true) -> "Cortex-A34 ARMv8-A"
            info.contains("0xd03", ignoreCase = true) -> "Cortex-A53 ARMv8-A"
            info.contains("0xd04", ignoreCase = true) -> "Cortex-A35 ARMv8-A"
            info.contains("0xd05", ignoreCase = true) -> "Cortex-A55 ARMv8.2-A"
            info.contains("0xd06", ignoreCase = true) -> "Cortex-A65 ARMv8.2-A"
            info.contains("0xd07", ignoreCase = true) -> "Cortex-A57 ARMv8-A"
            info.contains("0xd08", ignoreCase = true) -> "Cortex-A72 ARMv8-A"
            info.contains("0xd09", ignoreCase = true) -> "Cortex-A73 ARMv8-A"
            info.contains("0xd0a", ignoreCase = true) -> "Cortex-A75 ARMv8.2-A"
            info.contains("0xd0b", ignoreCase = true) -> "Cortex-A76 ARMv8.2-A"
            info.contains("0xd0d", ignoreCase = true) -> "Cortex-A77 ARMv8.2-A"
            info.contains("0xd0e", ignoreCase = true) -> "Cortex-A76AE ARMv8.2-A"
            info.contains("0xd41", ignoreCase = true) -> "Cortex-A78 ARMv8.2-A"
            info.contains("0xd43", ignoreCase = true) -> "Cortex-A65AE ARMv8.2-A"
            info.contains("0xd44", ignoreCase = true) -> "Cortex-X1 ARMv8.2-A"
            info.contains("0xd46", ignoreCase = true) -> "Cortex-A510 ARMv9-A"
            info.contains("0xd47", ignoreCase = true) -> "Cortex-A710 ARMv9-A"
            info.contains("0xd48", ignoreCase = true) -> "Cortex-X2 ARMv9-A"
            info.contains("0xd4d", ignoreCase = true) -> "Cortex-A715 ARMv9.2-A"
            info.contains("0xd4e", ignoreCase = true) -> "Cortex-X3 ARMv9-A"

            info.contains("0x002", ignoreCase = true) -> {
                when {
                    info.contains("0x3", ignoreCase = true) -> "Qualcomm Oryon V2 (Performance)"
                    info.contains("0x2", ignoreCase = true) -> "Qualcomm Oryon V2 (Efficiency)"
                    else -> "Qualcomm Oryon V2"
                }
            }

            info.contains("0x001", ignoreCase = true) -> {
                val parts = info.split(";").map { it.trim() }
                when {
                    parts.contains("0x2") || parts.contains("0x3") -> "Qualcomm Oryon V1 (Performance)"
                    parts.contains("0x4") || parts.contains("0x5") -> "Qualcomm Oryon V1 (Efficiency)"
                    else -> "Qualcomm Oryon V1"
                }
            }

            info.contains("kB", ignoreCase = true) -> parseFirstLong(info).toString()
            else -> info.trim().ifEmpty { "Unknown" }
        }
    }

    fun syncLinkOpenerComponent(context: Context, enabled: Boolean) {
        val pm = context.packageManager
        val componentName = ComponentName(context, LinkOpenerActivity::class.java)
        val currentState = pm.getComponentEnabledSetting(componentName)
        val alreadyDisabled = !enabled && (
            (currentState == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT) ||
                (currentState == PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
            )
        val alreadyEnabled = enabled && (currentState == PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        if (!alreadyDisabled && !alreadyEnabled) {
            val desiredState = if (enabled) {
                PackageManager.COMPONENT_ENABLED_STATE_ENABLED
            } else {
                PackageManager.COMPONENT_ENABLED_STATE_DISABLED
            }
            pm.setComponentEnabledSetting(componentName, desiredState, PackageManager.DONT_KILL_APP)
        }
    }

    fun isDefaultBrowser(context: Context): Boolean {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager?.isRoleAvailable(RoleManager.ROLE_BROWSER) == true) {
            return roleManager.isRoleHeld(RoleManager.ROLE_BROWSER)
        }
        val probeIntent = Intent(Intent.ACTION_VIEW, "https://example.com".toUri()).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
        }
        val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.resolveActivity(
                probeIntent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.resolveActivity(probeIntent, PackageManager.MATCH_DEFAULT_ONLY)
        }
        return resolved?.activityInfo?.packageName == context.packageName
    }

    fun createDefaultBrowserRequestIntent(context: Context): Intent {
        val roleManager = context.getSystemService(RoleManager::class.java)
        if (roleManager?.isRoleAvailable(RoleManager.ROLE_BROWSER) == true) {
            return roleManager.createRequestRoleIntent(RoleManager.ROLE_BROWSER)
        }
        return Intent(Settings.ACTION_MANAGE_DEFAULT_APPS_SETTINGS)
    }
}

object LogUtils {
    @Volatile var enableLog: Boolean = false
    fun d(tag: String, msg: String) {
        if (enableLog) Log.d(tag, msg)
    }
    fun e(tag: String, msg: String, t: Throwable? = null) {
        if (enableLog) Log.e(tag, msg, t)
    }
}

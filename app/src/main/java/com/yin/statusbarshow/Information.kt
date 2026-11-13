package com.yin.statusbarshow

import android.content.Context
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import java.util.Locale

@Composable
fun InformationScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("MyPrefs", Context.MODE_PRIVATE) }
    val coreCount = remember(prefs) { prefs.getInt("CPUCoreNumber", 0) }
    val cpuSubtitles = remember(prefs, coreCount) {
        Array(coreCount + 1) { term ->
            val ghz = prefs.getLong("CPU${term}MaxFreq", 0L).toFloat() / 1_000_000f
            val arch = MyFunction.getCPUArch(prefs.getString("CPU$term", "").orEmpty())
            String.format(Locale.US, "%.2fGHz %s", ghz, arch)
        }
    }
    val totalMemorySubtitle = remember(prefs) {
        val rawKb = MyFunction.getCPUArch(prefs.getString("TotalMemory", "").orEmpty()).toLongOrNull() ?: 0L
        val gb = rawKb.toFloat() / (1024f * 1024f)
        val mb = rawKb / 1024L
        String.format(Locale.US, "%.1f GB (%d MB)", gb, mb)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 760.dp)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            Text(
                text = "CPU Information",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
            )

            for (term in 0..coreCount) {
                SettingItem(
                    icon = Icons.Default.Memory,
                    title = "CPU$term",
                    subtitle = cpuSubtitles[term],
                    switchState = CPUDrawState.getOrElse(term) { true },
                ) { checked ->
                    if (term < CPUDrawState.size) {
                        CPUDrawState[term] = checked
                    }
                    prefs.edit { putBoolean("CPU${term}DrawState", checked) }
                }
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                thickness = 1.dp,
                color = Color.Gray.copy(alpha = 0.35f),
            )

            Text(
                text = "Memory Information",
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, bottom = 4.dp),
            )

            SettingItem(
                icon = Icons.Default.Memory,
                title = "Total Memory",
                subtitle = totalMemorySubtitle,
            )
        }
    }
}

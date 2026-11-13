package com.yin.statusbarshow

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.util.Locale

@Composable
fun HomeScreen() {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("MyPrefs", Context.MODE_PRIVATE) }
    val coreNum = remember(prefs) { prefs.getInt("CPUCoreNumber", 0) }
    val coreNames = remember(prefs, coreNum) {
        Array(coreNum + 1) { index ->
            val ghz = prefs.getLong("CPU${index}MaxFreq", 0L).toFloat() / 1_000_000f
            "CPU$index\n" + String.format(Locale.US, "%.1fGHz", ghz)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        val density = LocalDensity.current
        val effectiveWidthDp = minOf(maxWidth.value, 920f)
        val mainGraphHeightPx = with(density) {
            (effectiveWidthDp * 0.5f).coerceIn(150f, 220f).dp.roundToPx()
        }

        val coreCount = coreNum + 1
        val columnsPerRow = when {
            effectiveWidthDp >= 720f -> minOf(coreCount, 8).coerceAtLeast(1)
            effectiveWidthDp < 330f -> 2
            else -> ((coreCount + 1) / 2).coerceIn(2, 4)
        }
        val colWidthDp = effectiveWidthDp / columnsPerRow
        val miniGraphHeightPx = with(density) {
            (colWidthDp * 0.88f).coerceIn(72f, 118f).dp.roundToPx()
        }
        val coreRows = remember(coreNum, columnsPerRow) {
            (0..coreNum).asSequence().chunked(columnsPerRow).toList()
        }
        val isWideTwoColumn = effectiveWidthDp >= 720f

        Column(
            modifier = Modifier
                .widthIn(max = 920.dp)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(top = 8.dp, bottom = 16.dp),
        ) {
            SectionTitle("CPU Usage")

            UsageGraph("CPU", 20, mainGraphHeightPx, axisON = true, 2, "C")

            coreRows.forEach { rowCores ->
                CoreRow(
                    cores = rowCores,
                    columnsPerRow = columnsPerRow,
                    coreNames = coreNames,
                    height = miniGraphHeightPx,
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp),
                thickness = 1.dp,
                color = Color.Gray.copy(alpha = 0.35f),
            )

            if (isWideTwoColumn) {
                val sideGraphHeightPx = with(density) { 190.dp.roundToPx() }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        SectionTitle("Memory Usage")
                        UsageGraph("Memory", 20, sideGraphHeightPx, axisON = true, 1, "M")
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        SectionTitle("Net Speed")
                        UsageGraph("Net Speed", 20, sideGraphHeightPx, axisON = true, 2, "N")
                    }
                }
            } else {
                SectionTitle("Memory Usage")
                UsageGraph("Memory", 20, mainGraphHeightPx, axisON = true, 1, "M")

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 8.dp),
                    thickness = 1.dp,
                    color = Color.Gray.copy(alpha = 0.35f),
                )

                SectionTitle("Net Speed")
                UsageGraph("Net Speed", 20, mainGraphHeightPx, axisON = true, 2, "N")
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String) {
    Text(
        text = title,
        fontSize = 21.sp,
        fontWeight = FontWeight.Bold,
        fontFamily = FontFamily.Monospace,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 4.dp),
    )
}

@Composable
private fun CoreRow(
    cores: List<Int>,
    columnsPerRow: Int,
    coreNames: Array<String>,
    height: Int,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .padding(vertical = 2.dp)
            .fillMaxWidth(),
    ) {
        for (coreIndex in cores) {
            Box(modifier = Modifier.weight(1f)) {
                UsageGraph(coreNames[coreIndex], 10, height, axisON = false, 1, "C$coreIndex")
            }
        }
        val missing = columnsPerRow - cores.size
        if (missing > 0) {
            repeat(missing) {
                Spacer(modifier = Modifier.weight(1f))
            }
        }
    }
}

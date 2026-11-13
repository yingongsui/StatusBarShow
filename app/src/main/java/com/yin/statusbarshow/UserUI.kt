package com.yin.statusbarshow

import android.content.Context.MODE_PRIVATE
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Brightness4
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.edit
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.yin.statusbarshow.ui.theme.AppCurveColors
import com.yin.statusbarshow.ui.theme.BlueViolet
import com.yin.statusbarshow.ui.theme.DeepSkyBlue
import com.yin.statusbarshow.ui.theme.DodgerBlue
import com.yin.statusbarshow.ui.theme.ForestGreen
import kotlinx.coroutines.delay
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds

sealed class Screen(val route: String, val label: String, val icon: ImageVector) {
    data object Home : Screen("home", "Home", Icons.Default.Home)
    data object Profile : Screen("profile", "Info", Icons.Default.Info)
    data object Settings : Screen("settings", "Settings", Icons.Default.Settings)
}

@Composable
fun MainScreen() {
    val navController = rememberNavController()
    val items = remember { listOf(Screen.Home, Screen.Profile, Screen.Settings) }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTinyWindow = (maxWidth < 300.dp) && (maxHeight < 300.dp)
        val useNavRail = !isTinyWindow && ((maxWidth >= 600.dp) || (maxHeight < 480.dp))

        val backStackEntry by navController.currentBackStackEntryAsState()
        val currentRoute = backStackEntry?.destination?.route
        val selectedContentColor = MaterialTheme.colorScheme.onSurface
        val indicatorTint = MaterialTheme.colorScheme.primary.copy(alpha = 0.25f)

        fun navigateTo(route: String) {
            if (currentRoute != route) {
                navController.navigate(route) {
                    popUpTo(navController.graph.startDestinationId) {
                        saveState = true
                    }
                    launchSingleTop = true
                    restoreState = true
                }
            }
        }

        Scaffold(
            bottomBar = {
                if (!isTinyWindow && !useNavRail) {
                    NavigationBar {
                        items.forEach { screen ->
                            NavigationBarItem(
                                icon = { Icon(screen.icon, contentDescription = screen.label) },
                                label = { Text(screen.label) },
                                selected = currentRoute == screen.route,
                                onClick = { navigateTo(screen.route) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = selectedContentColor,
                                    unselectedIconColor = Color.Gray,
                                    selectedTextColor = selectedContentColor,
                                    indicatorColor = indicatorTint,
                                ),
                            )
                        }
                    }
                }
            },
        ) { innerPadding ->
            if (useNavRail) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface,
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        items.forEach { screen ->
                            NavigationRailItem(
                                icon = { Icon(screen.icon, contentDescription = screen.label) },
                                label = { Text(screen.label, fontSize = 11.sp) },
                                selected = currentRoute == screen.route,
                                onClick = { navigateTo(screen.route) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = selectedContentColor,
                                    unselectedIconColor = Color.Gray,
                                    selectedTextColor = selectedContentColor,
                                    indicatorColor = indicatorTint,
                                ),
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    VerticalDivider(color = Color.Gray.copy(alpha = 0.25f))
                    AppNavHost(
                        navController = navController,
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                    )
                }
            } else {
                AppNavHost(
                    navController = navController,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding),
                )
            }
        }
    }
}

@Composable
private fun AppNavHost(
    navController: NavHostController,
    modifier: Modifier = Modifier,
) {
    NavHost(
        navController = navController,
        startDestination = Screen.Home.route,
        modifier = modifier,
    ) {
        composable(Screen.Home.route) { HomeScreen() }
        composable(Screen.Profile.route) { InformationScreen() }
        composable(Screen.Settings.route) { SettingsScreen() }
    }
}

@Composable
fun UsageGraph(
    name: String,
    pointNum: Int,
    height: Int,
    axisON: Boolean,
    linenum: Int,
    type: String,
) {
    val textMeasurer = rememberTextMeasurer()
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences("MyPrefs", MODE_PRIVATE) }

    val color1 = AppCurveColors.getOrElse(appCurveColor1.intValue) { DodgerBlue }
    val color2 = AppCurveColors.getOrElse(appCurveColor2.intValue) { ForestGreen }
    val paintColor = remember(color1, color2) { arrayOf(color1, color2, BlueViolet) }

    val coreIndex = remember(type) { type.filter { it.isDigit() }.toIntOrNull() }
    var historyON by remember(name) { mutableStateOf(prefs.getBoolean("${name}_HIS_ON", false)) }

    val path = remember(linenum) { Array(linenum) { Path() } }
    val fillPath = remember { Path() }
    val curveStroke = remember {
        Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    }
    val axisTextStyle = remember {
        TextStyle(fontSize = 10.sp, color = Color.Gray, fontFamily = FontFamily.Monospace)
    }
    val tickTextStyle = remember {
        TextStyle(fontSize = 9.sp, color = Color.Gray, fontFamily = FontFamily.Monospace)
    }
    val surfaceTint = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.03f)
    val borderColor = Color.Gray.copy(alpha = 0.28f)
    val gridColor = Color.Gray.copy(alpha = 0.16f)
    val graphShape = remember { RoundedCornerShape(10.dp) }

    var points by remember(name, linenum, pointNum) {
        mutableStateOf(
            List(linenum) { row ->
                val saved = prefs.getString("${name}HIS$row", null)
                val arr = FloatArray(pointNum + 1)
                if (!saved.isNullOrBlank()) {
                    val parts = saved.split(' ')
                    val limit = minOf(parts.size, arr.size)
                    for (i in 0 until limit) {
                        arr[i] = parts[i].toFloatOrNull() ?: 0f
                    }
                }
                arr
            },
        )
    }

    var linetype by remember { mutableIntStateOf(0) }

    fun addPoint() {
        val updated = List(linenum) { idx ->
            val oldRow = points[idx]
            val newRow = FloatArray(pointNum + 1)
            oldRow.copyInto(newRow, destinationOffset = 0, startIndex = 1, endIndex = pointNum + 1)
            newRow[pointNum] = if (coreIndex != null) {
                if (CPUDrawState.getOrElse(coreIndex) { true }) {
                    cpuusage.getOrNull(coreIndex)?.getOrNull(linetype)?.toFloat() ?: 0f
                } else {
                    0f
                }
            } else {
                when (type) {
                    "C" -> if (idx == 0) totalcpuusage[0].toFloat() else totalcpuusage[1].toFloat()
                    "M" -> memusage.intValue.toFloat()
                    "N" -> if (idx == 0) netspeedRx.floatValue else netspeedTx.floatValue
                    else -> 0f
                }
            }
            newRow
        }
        points = updated

        if (historyON) {
            prefs.edit {
                updated.forEachIndexed { idx, rowArray ->
                    putString("${name}HIS$idx", rowArray.joinToString(" "))
                }
            }
        }
    }

    LaunchedEffect(name, historyON, type) {
        while (true) {
            delay(1000L.milliseconds)
            val isActive = if ((coreIndex != null) || (type == "C") || (type == "M")) {
                CMNotiState || CMFloatingState
            } else {
                NETNotiState || NetFloatingState
            }
            if (screenstate && isActive) {
                addPoint()
            }
        }
    }

    fun toggleHistory() {
        val nextState = !historyON
        historyON = nextState
        if (!nextState) {
            Toast.makeText(context, "History OFF", Toast.LENGTH_SHORT).show()
            val zeroStr = "0 ".repeat(pointNum + 1).trimEnd()
            prefs.edit {
                putBoolean("${name}_HIS_ON", false)
                for (row in 0 until linenum) {
                    putString("${name}HIS$row", zeroStr)
                }
            }
            points = List(linenum) { FloatArray(pointNum + 1) }
        } else {
            Toast.makeText(context, "History ON", Toast.LENGTH_SHORT).show()
            prefs.edit {
                putBoolean("${name}_HIS_ON", true)
                points.forEachIndexed { idx, rowArray ->
                    putString("${name}HIS$idx", rowArray.joinToString(" "))
                }
            }
        }
    }

    val heightDp = with(LocalDensity.current) { height.coerceAtLeast(1).toDp() }

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(heightDp)
            .padding(vertical = if (axisON) 6.dp else 4.dp, horizontal = if (axisON) 2.dp else 3.dp)
            .clip(graphShape)
            .background(surfaceTint)
            .border(1.dp, borderColor, graphShape)
            .pointerInput(name, linenum, pointNum) {
                detectTapGestures(
                    onLongPress = { toggleHistory() },
                    onDoubleTap = { linetype = if (linetype == 0) 1 else 0 },
                )
            },
    ) {
        if ((size.width <= 0f) || (size.height <= 0f)) return@Canvas

        val originX = if (axisON) 30.dp.toPx() else 6.dp.toPx()
        val endX = size.width - (if (axisON) 10.dp.toPx() else 6.dp.toPx())
        val endY = if (axisON) 20.dp.toPx() else 6.dp.toPx()
        val originY = size.height - (if (axisON) 10.dp.toPx() else 6.dp.toPx())
        if ((endX <= originX) || (originY <= endY)) return@Canvas

        val xscale = (endX - originX) / pointNum
        val yscale = (originY - endY) / 10f

        drawLine(color = borderColor, start = Offset(originX, originY), end = Offset(endX, originY), strokeWidth = 2f, cap = StrokeCap.Round)
        drawLine(color = borderColor, start = Offset(originX, endY), end = Offset(endX, endY), strokeWidth = 2f, cap = StrokeCap.Round)
        drawLine(color = borderColor, start = Offset(originX, originY), end = Offset(originX, endY), strokeWidth = 2f, cap = StrokeCap.Round)
        drawLine(color = borderColor, start = Offset(endX, originY), end = Offset(endX, endY), strokeWidth = 2f, cap = StrokeCap.Round)

        val isNet = (type == "N")
        val maxVal = if (isNet) {
            var peak = 100f
            for (row in points) {
                for (v in row) {
                    if (v > peak) peak = v
                }
            }
            peak
        } else {
            100f
        }
        val maxY = if (isNet) {
            when {
                maxVal <= 500f -> 500f
                maxVal <= 1024f -> 1024f
                maxVal <= (1024f * 10f) -> 1024f * 10f
                maxVal <= (1024f * 100f) -> 1024f * 100f
                else -> maxVal * 1.2f
            }
        } else {
            100f
        }

        if (!axisON) {
            val minDimDp = minOf(size.width, size.height).toDp().value
            val labelFontSize = (minDimDp * 0.145f).coerceIn(8.5f, 15f)
            val labelLayout = textMeasurer.measure(
                text = name,
                style = TextStyle(
                    fontSize = labelFontSize.sp,
                    color = Color.Gray.copy(alpha = 0.45f),
                    fontFamily = FontFamily.Monospace,
                    textAlign = TextAlign.Center,
                ),
            )
            drawText(
                textLayoutResult = labelLayout,
                topLeft = Offset(
                    x = originX + ((endX - originX - labelLayout.size.width) / 2f),
                    y = endY + ((originY - endY - labelLayout.size.height) / 2f),
                ),
            )
        } else {
            val unitText = if (isNet) {
                if (maxY >= 1024f) "(MB/s)" else "(KB/s)"
            } else {
                "(%)"
            }
            val unitLayout = textMeasurer.measure(unitText, style = axisTextStyle)
            drawText(
                textLayoutResult = unitLayout,
                topLeft = Offset(originX, ((endY - unitLayout.size.height) / 2f).coerceAtLeast(2f)),
            )

            val latestText = when (type) {
                "C" -> "${points[0][pointNum].roundToInt()}%"
                "M" -> "${points[0][pointNum].roundToInt()}%"
                "N" -> {
                    val rx = points[0][pointNum]
                    val tx = if (linenum > 1) points[1][pointNum] else 0f
                    "↓${formatNetRate(rx)}  ↑${formatNetRate(tx)}"
                }
                else -> ""
            }
            if (latestText.isNotEmpty()) {
                val liveStyle = axisTextStyle.copy(
                    color = paintColor[0],
                    fontWeight = FontWeight.Bold,
                )
                val liveLayout = textMeasurer.measure(latestText, style = liveStyle)
                drawText(
                    textLayoutResult = liveLayout,
                    topLeft = Offset(
                        x = (endX - liveLayout.size.width).coerceAtLeast(originX),
                        y = ((endY - liveLayout.size.height) / 2f).coerceAtLeast(2f),
                    ),
                )
            }
        }

        for (i in 0..pointNum) {
            val x = originX + (i * xscale)
            drawLine(color = borderColor, start = Offset(x, originY - 3f), end = Offset(x, originY + 3f), strokeWidth = 1.5f)
            drawLine(color = borderColor, start = Offset(x, endY - 3f), end = Offset(x, endY + 3f), strokeWidth = 1.5f)
        }

        for (i in 0..10) {
            val y = originY - (i * yscale)
            if (axisON && ((i % 2) == 0) && (i >= 2) && (i <= 8)) {
                drawLine(color = gridColor, start = Offset(originX, y), end = Offset(endX, y), strokeWidth = 1.5f)
            }
            drawLine(color = borderColor, start = Offset(originX - 3f, y), end = Offset(originX + 3f, y), strokeWidth = 1.5f)
            drawLine(color = borderColor, start = Offset(endX - 3f, y), end = Offset(endX + 3f, y), strokeWidth = 1.5f)

            if (((i % 2) == 0) && axisON) {
                val labelText = if (isNet) {
                    val valKb = (maxY / 10f) * i
                    when {
                        maxY == 1024f -> String.format(Locale.US, "%.1f", valKb / 1024f)
                        maxY > 1024f -> String.format(Locale.US, "%.0f", valKb / 1024f)
                        else -> String.format(Locale.US, "%.0f", valKb)
                    }
                } else {
                    (i * 10).toString()
                }
                val tickLayout = textMeasurer.measure(labelText, style = tickTextStyle)
                drawText(
                    textLayoutResult = tickLayout,
                    topLeft = Offset(
                        x = (originX - tickLayout.size.width - 4.dp.toPx()).coerceAtLeast(2f),
                        y = y - (tickLayout.size.height / 2f),
                    ),
                )
            }
        }

        val spanY = 10f * yscale
        for (itIdx in 0 until linenum) {
            val currentPath = path[itIdx]
            currentPath.reset()
            val row = points[itIdx]
            val norm0 = (row[0] / maxY).coerceIn(0f, 1f)
            currentPath.moveTo(originX, originY - (norm0 * spanY))
            for (i in 1..pointNum) {
                val normVal = (row[i] / maxY).coerceIn(0f, 1f)
                currentPath.lineTo(
                    originX + (i * xscale),
                    originY - (normVal * spanY),
                )
            }
            val lineColor = paintColor[if (coreIndex != null) linetype else itIdx]
            if (itIdx == 0) {
                fillPath.reset()
                fillPath.addPath(currentPath)
                fillPath.lineTo(endX, originY)
                fillPath.lineTo(originX, originY)
                fillPath.close()
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(lineColor.copy(alpha = 0.2f), Color.Transparent),
                        startY = endY,
                        endY = originY,
                    ),
                )
            }
            drawPath(
                path = currentPath,
                color = lineColor,
                style = curveStroke,
            )
        }
    }
}

private fun formatNetRate(kbPerSec: Float): String =
    if (kbPerSec >= 1024f) {
        String.format(Locale.US, "%.1fM", kbPerSec / 1024f)
    } else {
        String.format(Locale.US, "%.0fK", kbPerSec)
    }

@Composable
fun SettingItem(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    switchScale: Float = 1f,
    switchState: Boolean = false,
    enabled: Boolean = true,
    onSwitchChange: ((Boolean) -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(26.dp))

        Spacer(modifier = Modifier.width(14.dp))

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
            )
            subtitle?.let {
                Text(
                    text = it,
                    fontSize = 13.sp,
                    color = Color.Gray,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 2,
                    fontFamily = FontFamily.Monospace,
                )
            }
        }

        onSwitchChange?.let { onChange ->
            Spacer(modifier = Modifier.width(8.dp))
            Switch(
                checked = switchState,
                onCheckedChange = onChange,
                enabled = enabled,
                modifier = Modifier.scale(switchScale),
            )
        }
    }
}

@Composable
private fun LabeledSettingRow(
    icon: ImageVector,
    title: String,
    content: @Composable RowScope.() -> Unit,
) {
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        if (maxWidth < 460.dp) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = title,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.widthIn(min = 110.dp, max = 148.dp),
                )
                Spacer(modifier = Modifier.width(12.dp))
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    content = content,
                )
            }
        }
    }
}

@Composable
fun ColorPickerRow(
    title: String,
    colors: List<Color>,
    selectedIndex: Int,
    onColorSelected: (Int) -> Unit,
) {
    val activeBorderColor = MaterialTheme.colorScheme.onSurface
    val swatchShape = remember { RoundedCornerShape(6.dp) }

    LabeledSettingRow(icon = Icons.Default.Palette, title = title) {
        colors.forEachIndexed { index, color ->
            val isSelected = (index == selectedIndex)
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(swatchShape)
                    .background(color)
                    .border(
                        width = if (isSelected) 3.dp else 1.5.dp,
                        color = if (isSelected) activeBorderColor else Color.Gray,
                        shape = swatchShape,
                    )
                    .clickable { onColorSelected(index) },
            )
        }
    }
}

@Composable
fun ThemeSwatchRow(
    title: String,
    selectedIndex: Int,
    onThemeSelected: (Int) -> Unit,
) {
    val themes = remember { listOf("Dark", "Light") }
    val activeBorderColor = MaterialTheme.colorScheme.onSurface
    val itemShape = remember { RoundedCornerShape(8.dp) }

    LabeledSettingRow(icon = Icons.Default.Brightness4, title = title) {
        themes.forEachIndexed { index, name ->
            val isSelected = (index == selectedIndex)
            val innerBg = if (index == 0) Color.Black else Color.White
            val textColor = if (index == 0) Color.White else Color.Black
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(34.dp)
                    .clip(itemShape)
                    .background(innerBg)
                    .border(
                        width = if (isSelected) 3.dp else 1.5.dp,
                        color = if (isSelected) activeBorderColor else Color.Gray,
                        shape = itemShape,
                    )
                    .clickable { onThemeSelected(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = name,
                    fontSize = 13.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = textColor,
                )
            }
        }
    }
}

@Composable
fun OptionSwatchRow(
    icon: ImageVector,
    title: String,
    contents: Array<String>,
    selectedIndex: Int,
    onOptionSelected: (Int) -> Unit,
) {
    val mainColor = AppCurveColors.getOrElse(appCurveColor1.intValue) { DodgerBlue }
    val subColor = AppCurveColors.getOrElse(appCurveColor2.intValue) { ForestGreen }
    val optionShape = remember { RoundedCornerShape(6.dp) }

    LabeledSettingRow(icon = icon, title = title) {
        contents.forEachIndexed { index, text ->
            val isSelected = (index == selectedIndex)
            val activeColor = if (title == "CPU") {
                if (index == 0) mainColor else subColor
            } else {
                mainColor
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(30.dp)
                    .clip(optionShape)
                    .background(if (isSelected) activeColor else Color.Transparent)
                    .border(
                        width = if (isSelected) 2.5.dp else 1.5.dp,
                        color = if (isSelected) activeColor else Color.Gray,
                        shape = optionShape,
                    )
                    .clickable { onOptionSelected(index) },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = text,
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    color = if (isSelected) Color.White else Color.Gray,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun ValueSliderBar(
    modifier: Modifier = Modifier,
    title: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    onValueChangeFinished: (() -> Unit)? = null,
    valueRange: ClosedFloatingPointRange<Float> = 500f..3000f,
    unit: String = "",
) {
    var sliderWidthPx by remember { mutableIntStateOf(0) }
    val pillShape = remember { RoundedCornerShape(10.dp) }

    Box(modifier = modifier.fillMaxWidth()) {
        Column {
            Text(
                text = title,
                modifier = Modifier.padding(bottom = 8.dp),
                fontSize = 15.sp,
                fontWeight = FontWeight.Medium,
                fontFamily = FontFamily.Monospace,
                style = MaterialTheme.typography.bodyLarge,
            )
            Slider(
                value = value,
                onValueChange = onValueChange,
                onValueChangeFinished = onValueChangeFinished,
                valueRange = valueRange,
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coordinates ->
                        sliderWidthPx = coordinates.size.width
                    },
                steps = 4,
            )

            Box(
                modifier = Modifier
                    .offset {
                        val badgeWidthPx = 54.dp.roundToPx()
                        val fraction = ((value - valueRange.start) / (valueRange.endInclusive - valueRange.start))
                            .coerceIn(0f, 1f)
                        val rawOffset = ((sliderWidthPx * fraction) - (badgeWidthPx / 2f)).roundToInt()
                        val maxOffset = (sliderWidthPx - badgeWidthPx).coerceAtLeast(0)
                        IntOffset(rawOffset.coerceIn(0, maxOffset), 0)
                    },
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "${value.roundToInt()}$unit",
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = FontFamily.Monospace,
                    color = DeepSkyBlue,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .background(Color(0xFF1C1C1E), shape = pillShape)
                        .border(1.dp, Color.Gray, shape = pillShape)
                        .width(54.dp)
                        .padding(vertical = 2.dp),
                )
            }
        }
    }
}

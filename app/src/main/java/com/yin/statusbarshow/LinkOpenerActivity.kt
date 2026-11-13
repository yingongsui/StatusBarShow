package com.yin.statusbarshow

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import androidx.core.net.toUri
import com.yin.statusbarshow.ui.theme.StatusBarShowTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class BrowserTarget(
    val packageName: String,
    val activityName: String,
    val label: String,
    val icon: ImageBitmap?,
)

class LinkOpenerActivity : ComponentActivity() {

    private var targetUri by mutableStateOf<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        AppState.ensureInitialized(applicationContext)
        super.onCreate(savedInstanceState)

        val uri = extractWebUri(intent)
        if (uri == null) {
            finish()
            return
        }
        targetUri = uri

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
            navigationBarStyle = SystemBarStyle.auto(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT,
            ),
        )

        setContent {
            StatusBarShowTheme {
                targetUri?.let { activeUri ->
                    LinkOpenerDialogScreen(
                        uri = activeUri,
                        onSelectTarget = { target ->
                            launchTarget(activeUri, target)
                        },
                        onCopyUrl = {
                            copyUrlToClipboard(activeUri)
                        },
                    ) {
                        finish()
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val uri = extractWebUri(intent)
        if (uri == null) {
            finish()
        } else {
            targetUri = uri
        }
    }

    private fun extractWebUri(intent: Intent?): Uri? {
        if (intent?.action != Intent.ACTION_VIEW) return null
        val uri = intent.data ?: return null
        val scheme = uri.scheme?.lowercase() ?: return null
        return if ((scheme == "http") || (scheme == "https")) uri else null
    }

    private fun launchTarget(uri: Uri, target: BrowserTarget) {
        val launchIntent = Intent(Intent.ACTION_VIEW, uri).apply {
            addCategory(Intent.CATEGORY_BROWSABLE)
            component = ComponentName(target.packageName, target.activityName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        try {
            startActivity(launchIntent)
        } catch (e: Exception) {
            LogUtils.e("LinkOpenerActivity", "Failed to launch ${target.packageName}", e)
            Toast.makeText(this, "Unable to open in ${target.label}", Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    @Suppress("UsePropertyAccessSyntax")
    private fun copyUrlToClipboard(uri: Uri) {
        val clipboard = getSystemService(ClipboardManager::class.java)
        clipboard?.setPrimaryClip(ClipData.newPlainText("URL", uri.toString()))
        Toast.makeText(this, "Link copied", Toast.LENGTH_SHORT).show()
    }
}

@Composable
private fun LinkOpenerDialogScreen(
    uri: Uri,
    onSelectTarget: (BrowserTarget) -> Unit,
    onCopyUrl: () -> Unit,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val iconSizePx = with(LocalDensity.current) { 42.dp.roundToPx() }
    val isDark = appThemeMode.intValue == 0
    val cardBg = if (isDark) Color(0xFF1C1C1E) else Color.White
    val contentColor = if (isDark) Color.White else Color.Black
    val secondaryColor = if (isDark) Color(0xFFB0B0B0) else Color(0xFF666666)
    val borderColor = if (isDark) Color(0xFF48484A) else Color.Gray
    val dividerColor = if (isDark) Color(0xFF3A3A3C) else Color(0xFFE0E0E0)

    var targets by remember(uri) { mutableStateOf<List<BrowserTarget>?>(null) }

    LaunchedEffect(uri, iconSizePx) {
        targets = withContext(Dispatchers.IO) {
            loadBrowserTargets(context, uri, iconSizePx)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.55f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Card(
            modifier = Modifier
                .padding(horizontal = 24.dp)
                .widthIn(min = 240.dp, max = 300.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                ) {},
            colors = CardDefaults.cardColors(
                containerColor = cardBg,
                contentColor = contentColor,
            ),
            border = BorderStroke(1.dp, borderColor),
            shape = RoundedCornerShape(16.dp),
            elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
        ) {
            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 6.dp, top = 10.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Default.OpenInBrowser,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Open link with",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = FontFamily.Monospace,
                        color = contentColor,
                        modifier = Modifier.weight(1f),
                    )
                    IconButton(
                        onClick = onCopyUrl,
                        modifier = Modifier.size(32.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Default.ContentCopy,
                            contentDescription = "Copy URL",
                            tint = contentColor,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }

                Text(
                    text = uri.toString(),
                    fontSize = 11.sp,
                    color = secondaryColor,
                    fontFamily = FontFamily.Monospace,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 10.dp),
                )

                HorizontalDivider(color = dividerColor)

                val loadedTargets = targets
                when {
                    loadedTargets == null -> {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(24.dp))
                        }
                    }

                    loadedTargets.isEmpty() -> {
                        Text(
                            text = "No other browser app found",
                            fontSize = 13.sp,
                            color = secondaryColor,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(16.dp),
                        )
                    }

                    else -> {
                        val rows = remember(loadedTargets) { loadedTargets.chunked(4) }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 180.dp)
                                .verticalScroll(rememberScrollState())
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            rows.forEach { rowTargets ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    rowTargets.forEach { target ->
                                        BrowserIconItem(
                                            target = target,
                                            tintColor = contentColor,
                                        ) {
                                            onSelectTarget(target)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                HorizontalDivider(color = dividerColor)

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    TextButton(
                        onClick = onDismiss,
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            text = "Cancel",
                            fontSize = 13.sp,
                            fontFamily = FontFamily.Monospace,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BrowserIconItem(
    target: BrowserTarget,
    tintColor: Color,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        if (target.icon != null) {
            Image(
                bitmap = target.icon,
                contentDescription = target.label,
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(10.dp)),
            )
        } else {
            Icon(
                imageVector = Icons.Default.OpenInBrowser,
                contentDescription = target.label,
                tint = tintColor,
                modifier = Modifier.size(36.dp),
            )
        }
    }
}

private fun loadBrowserTargets(
    context: Context,
    uri: Uri,
    iconSizePx: Int,
): List<BrowserTarget> {
    val pm = context.packageManager
    val selfPkg = context.packageName

    fun queryActivities(intent: Intent, flags: Int) =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(flags.toLong()))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(intent, flags)
        }

    fun isGenericSchemeFilter(filter: IntentFilter?, scheme: String): Boolean {
        return (filter == null) || (
            filter.hasDataScheme(scheme) &&
                (filter.countDataAuthorities() == 0) &&
                (filter.countDataPaths() == 0) &&
                (filter.countDataTypes() == 0)
            )
    }

    val queryFlags = PackageManager.MATCH_DEFAULT_ONLY or
        PackageManager.MATCH_ALL or
        PackageManager.GET_RESOLVED_FILTER

    val httpIntent = Intent(Intent.ACTION_VIEW, "http://example.invalid/".toUri())
        .addCategory(Intent.CATEGORY_BROWSABLE)
    val httpsIntent = Intent(Intent.ACTION_VIEW, "https://example.invalid/".toUri())
        .addCategory(Intent.CATEGORY_BROWSABLE)

    val httpGenericList = queryActivities(httpIntent, queryFlags).filter { info ->
        val actInfo = info.activityInfo ?: return@filter false
        actInfo.exported &&
            (actInfo.packageName != selfPkg) &&
            isGenericSchemeFilter(info.filter, "http")
    }
    val httpsGenericList = queryActivities(httpsIntent, queryFlags).filter { info ->
        val actInfo = info.activityInfo ?: return@filter false
        actInfo.exported &&
            (actInfo.packageName != selfPkg) &&
            isGenericSchemeFilter(info.filter, "https")
    }

    val httpPackages = httpGenericList.asSequence().mapNotNull { it.activityInfo?.packageName }.toSet()
    val httpsPackages = httpsGenericList.asSequence().mapNotNull { it.activityInfo?.packageName }.toSet()
    val bothPackages = httpPackages intersect httpsPackages

    val targetScheme = uri.scheme?.lowercase() ?: "https"
    val primaryList = (if (targetScheme == "http") httpGenericList else httpsGenericList)
        .filter { it.activityInfo?.packageName in bothPackages }

    val appBrowserPackages = queryActivities(
        Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_APP_BROWSER),
        PackageManager.MATCH_ALL,
    ).asSequence().mapNotNull { it.activityInfo?.packageName }.toSet()

    val strictBrowserList = primaryList.filter { it.activityInfo?.packageName in appBrowserPackages }
    val finalCandidates = strictBrowserList.ifEmpty { primaryList }

    return finalCandidates
        .asSequence()
        .mapNotNull { info ->
            val actInfo = info.activityInfo ?: return@mapNotNull null
            val label = info.loadLabel(pm).toString().ifBlank { actInfo.packageName }
            val icon = runCatching {
                drawableToImageBitmap(info.loadIcon(pm), iconSizePx)
            }.getOrNull()
            BrowserTarget(
                packageName = actInfo.packageName,
                activityName = actInfo.name,
                label = label,
                icon = icon,
            )
        }
        .distinctBy { (packageName) -> packageName }
        .sortedBy { (_, _, label) -> label.lowercase() }
        .toList()
}

private fun drawableToImageBitmap(drawable: Drawable, sizePx: Int): ImageBitmap {
    val targetSize = sizePx.coerceAtLeast(1)
    val bitmap = createBitmap(targetSize, targetSize)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, targetSize, targetSize)
    drawable.draw(canvas)
    return bitmap.asImageBitmap()
}

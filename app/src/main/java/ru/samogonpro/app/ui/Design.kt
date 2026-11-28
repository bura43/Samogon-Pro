package ru.samogonpro.app.ui

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import ru.samogonpro.app.data.Settings

private val night = darkColorScheme(
    primary = Color(0xFFFFBA8C), onPrimary = Color(0xFF492509),
    primaryContainer = Color(0xFF6A361B), onPrimaryContainer = Color(0xFFFFDBC5),
    secondary = Color(0xFFF0C181), secondaryContainer = Color(0xFF523B23),
    onSecondaryContainer = Color(0xFFFFDFB7), tertiary = Color(0xFFE4BF99),
    background = Color(0xFF191616), onBackground = Color(0xFFF9EEEA),
    surface = Color(0xFF211C1B), onSurface = Color(0xFFF9EEEA),
    surfaceVariant = Color(0xFF332927), onSurfaceVariant = Color(0xFFD8C4BC),
    surfaceContainer = Color(0xFF2A2220), surfaceContainerHigh = Color(0xFF392E2A),
    outline = Color(0xFF997F74), outlineVariant = Color(0xFF4F3D37)
)
private val day = lightColorScheme(
    primary = Color(0xFF88451C), onPrimary = Color.White,
    primaryContainer = Color(0xFFFFDBC5), onPrimaryContainer = Color(0xFF311300),
    secondary = Color(0xFF6D522E), secondaryContainer = Color(0xFFFFDFB7),
    onSecondaryContainer = Color(0xFF261904), tertiary = Color(0xFF735337),
    background = Color(0xFFFFF8F4), onBackground = Color(0xFF251A16),
    surface = Color(0xFFFFF8F4), onSurface = Color(0xFF251A16),
    surfaceVariant = Color(0xFFF5DED3), onSurfaceVariant = Color(0xFF574138),
    surfaceContainer = Color(0xFFF8EDE7), surfaceContainerHigh = Color(0xFFF4E5DE),
    outline = Color(0xFF8B7064), outlineVariant = Color(0xFFDFBFB0)
)

private val typography = Typography().run {
    copy(
        displaySmall = displaySmall.copy(fontWeight = FontWeight.SemiBold, letterSpacing = (-0.6).sp),
        headlineMedium = headlineMedium.copy(fontWeight = FontWeight.SemiBold),
        titleLarge = titleLarge.copy(fontWeight = FontWeight.SemiBold),
        titleMedium = titleMedium.copy(fontWeight = FontWeight.SemiBold),
        labelSmall = labelSmall.copy(letterSpacing = 0.sp)
    )
}

@Composable
fun CopperTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = when (settings.theme) {
        "light" -> false
        "dark" -> true
        else -> isSystemInDarkTheme()
    }
    val context = LocalContext.current
    val color = if (settings.dynamic && Build.VERSION.SDK_INT >= 31) {
        if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
    } else if (dark) night else day
    SideEffect {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, window.decorView)
            controller.isAppearanceLightStatusBars = !dark
            controller.isAppearanceLightNavigationBars = !dark
        }
    }
    MaterialTheme(colorScheme = color, typography = typography, content = content)
}

@Composable
fun Screen(content: @Composable ColumnScope.() -> Unit) {
    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.TopCenter) {
        Column(
            Modifier.widthIn(max = 790.dp).fillMaxSize().verticalScroll(rememberScrollState())
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
            content = content
        )
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    OutlinedCard(
        modifier.fillMaxWidth(), RoundedCornerShape(22.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(9.dp), content = content)
    }
}

@Composable
fun Heading(title: String, detail: String? = null) {
    Text(title, style = MaterialTheme.typography.headlineMedium)
    if (detail != null) Muted(detail)
}

@Composable
fun Section(title: String) {
    Text(title, style = MaterialTheme.typography.titleLarge)
}

@Composable
fun Muted(value: String, modifier: Modifier = Modifier) {
    Text(value, modifier, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
}

@Composable
fun Empty(value: String) = Panel { Muted(value) }

@Composable
fun ActionRow(title: String, subtitle: String = "", onClick: () -> Unit) {
    OutlinedCard(
        onClick, Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 58.dp).padding(horizontal = 15.dp, vertical = 11.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (subtitle.isNotBlank()) Muted(subtitle)
            }
            Text("›", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun Actions(content: @Composable () -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) { content() }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun <T> Choice(label: String, selected: T, values: List<T>, title: (T) -> String, pick: (T) -> Unit) {
    val opened = androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    ExposedDropdownMenuBox(opened.value, { opened.value = it }) {
        OutlinedTextField(
            title(selected), {}, Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
            label = { Text(label) }, readOnly = true, singleLine = true,
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(opened.value) }, shape = RoundedCornerShape(14.dp)
        )
        ExposedDropdownMenu(opened.value, { opened.value = false }) {
            values.forEach {
                DropdownMenuItem({ Text(title(it)) }, {
                    pick(it)
                    opened.value = false
                })
            }
        }
    }
}

@Composable
fun Entry(label: String, value: String, update: (String) -> Unit, numeric: Boolean = false,
          unit: String = "", signed: Boolean = false, multiline: Boolean = false, invalid: Boolean = false) {
    OutlinedTextField(
        value, update, Modifier.fillMaxWidth(), label = { Text(label) },
        suffix = if (unit.isBlank()) null else ({ Text(unit) }),
        singleLine = !multiline, minLines = if (multiline) 3 else 1, maxLines = if (multiline) 6 else 1,
        keyboardOptions = KeyboardOptions(keyboardType = if (numeric && !signed) KeyboardType.Decimal else KeyboardType.Text),
        isError = invalid, shape = RoundedCornerShape(14.dp)
    )
}

@Composable
fun Toggle(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f))
        Switch(checked, onChange)
    }
}

@Composable
fun Confirm(title: String, message: String, confirm: String, dismiss: () -> Unit, proceed: () -> Unit) {
    AlertDialog(onDismissRequest = dismiss, title = { Text(title) }, text = { Text(message) },
        confirmButton = { Button({ dismiss(); proceed() }) { Text(confirm) } },
        dismissButton = { TextButton(dismiss) { Text("Отмена") } })
}

@Composable
fun ResultNumber(value: String, caption: String) {
    Text(value, style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.primary,
        fontFamily = FontFamily.SansSerif)
    Text(caption, style = MaterialTheme.typography.titleMedium)
}

fun formatted(value: Double, digits: Int): String {
    val precision = digits.coerceIn(0, 8)
    val format = java.text.NumberFormat.getNumberInstance(Locale.forLanguageTag("ru-RU")).apply {
        maximumFractionDigits = precision
        isGroupingUsed = true
    }
    val normalized = if (abs(value) < 0.5 * Math.pow(10.0, -precision.toDouble())) 0.0 else value
    return format.format(normalized)
}

fun localDateTime(value: Long) = Instant.ofEpochMilli(value).atZone(ZoneId.systemDefault())
fun dateLabel(value: Long, time: Boolean = false) =
    localDateTime(value).format(DateTimeFormatter.ofPattern(if (time) "dd.MM.yyyy HH:mm" else "dd.MM.yyyy"))

package com.rasa.app.core.design

import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.rasa.app.core.common.DateUtils
import com.rasa.app.core.common.Fa
import com.rasa.app.core.common.Jalali

@Composable
fun <T> rasaSpec(ms: Int = 400): AnimationSpec<T> =
    if (LocalReduceMotion.current) snap() else tween(ms, easing = FastOutSlowInEasing)

@Composable
fun RasaBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(modifier.fillMaxSize().background(LocalRasaColors.current.backgroundBrush), content = content)
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    tint: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val x = LocalRasaColors.current
    val shape = RoundedCornerShape(24.dp)
    val container = tint ?: MaterialTheme.colorScheme.surface.copy(alpha = if (x.isDark) 0.78f else 0.92f)
    val border = BorderStroke(1.dp, if (x.isDark) Color.White.copy(alpha = 0.08f) else MaterialTheme.colorScheme.outlineVariant)
    val colors = CardDefaults.cardColors(containerColor = container)
    if (onClick != null) {
        Card(onClick = onClick, modifier = modifier, shape = shape, colors = colors, border = border) {
            Column(Modifier.padding(16.dp), content = content)
        }
    } else {
        Card(modifier = modifier, shape = shape, colors = colors, border = border) {
            Column(Modifier.padding(16.dp), content = content)
        }
    }
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier, action: (@Composable () -> Unit)? = null) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        action?.invoke()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RasaTopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    TopAppBar(
        title = { Text(title, style = MaterialTheme.typography.titleLarge) },
        navigationIcon = {
            if (onBack != null) IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "بازگشت")
            }
        },
        actions = actions,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.Transparent)
    )
}

@Composable
fun ProgressRing(
    progress: Float,
    modifier: Modifier = Modifier.size(72.dp),
    stroke: Dp = 8.dp,
    color: Color = MaterialTheme.colorScheme.primary,
    track: Color = MaterialTheme.colorScheme.outlineVariant,
    content: @Composable BoxScope.() -> Unit = {}
) {
    val anim by animateFloatAsState(progress.coerceIn(0f, 1f), animationSpec = rasaSpec(900), label = "ring")
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val s = stroke.toPx()
            val topLeft = Offset(s / 2, s / 2)
            val arc = Size(size.width - s, size.height - s)
            drawArc(track, 0f, 360f, false, topLeft = topLeft, size = arc, style = Stroke(s, cap = StrokeCap.Round))
            if (anim > 0f) drawArc(color, -90f, 360f * anim, false, topLeft = topLeft, size = arc, style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, message: String, actionLabel: String? = null, onAction: (() -> Unit)? = null) {
    Column(
        Modifier.fillMaxWidth().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            Modifier.size(72.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center
        ) { Icon(icon, null, Modifier.size(36.dp), tint = MaterialTheme.colorScheme.primary) }
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        Text(message, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(4.dp))
            Button(onClick = onAction) { Text(actionLabel) }
        }
    }
}

@Composable
fun ConfirmDialog(
    title: String, message: String, confirmLabel: String,
    danger: Boolean = false, onConfirm: () -> Unit, onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            TextButton(onClick = onConfirm) {
                Text(confirmLabel, color = if (danger) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } }
    )
}

@Composable
fun RasaTextField(
    value: String, onValueChange: (String) -> Unit, label: String,
    modifier: Modifier = Modifier.fillMaxWidth(), singleLine: Boolean = true, minLines: Int = 1,
    keyboardType: KeyboardType = KeyboardType.Text, suffix: String? = null, supporting: String? = null
) {
    OutlinedTextField(
        value = value, onValueChange = onValueChange, label = { Text(label) },
        modifier = modifier, singleLine = singleLine, minLines = minLines,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        suffix = suffix?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } }
    )
}

/** فیلد عددی که ارقام فارسی و لاتین را می‌پذیرد */
@Composable
fun NumberField(
    value: Double?, onValue: (Double?) -> Unit, label: String,
    modifier: Modifier = Modifier.fillMaxWidth(), suffix: String? = null, supporting: String? = null
) {
    var text by remember { mutableStateOf(value?.let { Fa.n(it, 2) } ?: "") }
    OutlinedTextField(
        value = text,
        onValueChange = { t -> text = t; onValue(if (t.isBlank()) null else Fa.parseDouble(t)) },
        label = { Text(label) }, modifier = modifier, singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        suffix = suffix?.takeIf { it.isNotBlank() }?.let { { Text(it) } },
        supportingText = supporting?.let { { Text(it) } },
        isError = text.isNotBlank() && Fa.parseDouble(text) == null
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ColorPickerRow(selected: Int, onSelect: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        RasaPalette.colors.forEach { c ->
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(Color(c)).clickable { onSelect(c) },
                contentAlignment = Alignment.Center
            ) { if (c == selected) Icon(Icons.Rounded.Check, "انتخاب‌شده", tint = Color.White) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun IconPickerGrid(selected: String, tint: Color, onSelect: (String) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        RasaIcons.all.forEach { (key, icon) ->
            val sel = key == selected
            Box(
                Modifier.size(44.dp).clip(RoundedCornerShape(14.dp))
                    .background(if (sel) tint.copy(alpha = 0.25f) else MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onSelect(key) },
                contentAlignment = Alignment.Center
            ) { Icon(icon, key, tint = if (sel) tint else MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }
}

/** چیپ‌های تک‌انتخابی */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> ChoiceChips(options: List<Pair<T, String>>, selected: T?, onSelect: (T) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { (key, label) ->
            FilterChip(selected = key == selected, onClick = { onSelect(key) }, label = { Text(label) })
        }
    }
}

@Composable
fun SwitchRow(title: String, subtitle: String? = null, checked: Boolean, onChecked: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().clickable { onChecked(!checked) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            if (subtitle != null) Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onChecked)
    }
}

@Composable
fun StatPill(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.clip(RoundedCornerShape(18.dp)).background(color.copy(alpha = 0.14f)).padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium, color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

/** انتخاب‌گر تاریخ شمسی */
@Composable
fun JalaliDatePickerDialog(initial: Long, onDismiss: () -> Unit, onPick: (Long) -> Unit) {
    val start = remember { Jalali.fromEpochDay(initial) }
    var year by remember { mutableIntStateOf(start.year) }
    var month by remember { mutableIntStateOf(start.month) }
    var selected by remember { mutableLongStateOf(initial) }
    val today = remember { DateUtils.today() }

    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(selected) }) { Text("تأیید") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { if (month == 1) { month = 12; year -= 1 } else month -= 1 }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, "ماه قبل")
                    }
                    Text(
                        "${Jalali.monthNames[month - 1]} ${Fa.n(year)}",
                        Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium
                    )
                    IconButton(onClick = { if (month == 12) { month = 1; year += 1 } else month += 1 }) {
                        Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, "ماه بعد")
                    }
                }
                Row(Modifier.fillMaxWidth()) {
                    Jalali.weekdayShort.forEach {
                        Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                val first = Jalali.toEpochDay(year, month, 1)
                val offset = DateUtils.weekdayIndex(first)
                val days = Jalali.daysInMonth(year, month)
                val cells = offset + days
                val rows = (cells + 6) / 7
                for (r in 0 until rows) {
                    Row(Modifier.fillMaxWidth()) {
                        for (c in 0 until 7) {
                            val idx = r * 7 + c
                            val dayNum = idx - offset + 1
                            if (dayNum < 1 || dayNum > days) {
                                Spacer(Modifier.weight(1f).height(40.dp))
                            } else {
                                val epoch = first + dayNum - 1
                                val isSel = epoch == selected
                                Box(
                                    Modifier.weight(1f).height(40.dp).padding(2.dp).clip(CircleShape)
                                        .background(if (isSel) MaterialTheme.colorScheme.primary else Color.Transparent)
                                        .clickable { selected = epoch },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        Fa.n(dayNum), style = MaterialTheme.typography.bodyMedium,
                                        color = when {
                                            isSel -> MaterialTheme.colorScheme.onPrimary
                                            epoch == today -> MaterialTheme.colorScheme.primary
                                            else -> MaterialTheme.colorScheme.onSurface
                                        }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimePickerDialogRasa(initialMinutes: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val state = rememberTimePickerState(initialHour = initialMinutes / 60, initialMinute = initialMinutes % 60, is24Hour = true)
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = { onPick(state.hour * 60 + state.minute) }) { Text("تأیید") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("انصراف") } },
        text = { Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { TimePicker(state = state) } }
    )
}

/** دکمه‌ی انتخاب تاریخ با نمایش شمسی */
@Composable
fun DateField(label: String, epochDay: Long, onChange: (Long) -> Unit, modifier: Modifier = Modifier.fillMaxWidth()) {
    var open by remember { mutableStateOf(false) }
    OutlinedButton(onClick = { open = true }, modifier = modifier, shape = RoundedCornerShape(16.dp)) {
        Text("$label: ${Fa.dateLong(epochDay)}")
    }
    if (open) JalaliDatePickerDialog(epochDay, { open = false }) { onChange(it); open = false }
}

/** دکمه‌ی انتخاب ساعت (اختیاری) */
@Composable
fun TimeField(label: String, minutes: Int?, onChange: (Int?) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        OutlinedButton(onClick = { open = true }, shape = RoundedCornerShape(16.dp)) {
            Text("$label: ${minutes?.let { Fa.time(it) } ?: "ثبت نشده"}")
        }
        if (minutes != null) TextButton(onClick = { onChange(null) }) { Text("حذف") }
    }
    if (open) TimePickerDialogRasa(minutes ?: 8 * 60, { open = false }) { onChange(it); open = false }
}

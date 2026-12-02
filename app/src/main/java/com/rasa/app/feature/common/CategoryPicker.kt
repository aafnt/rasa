package com.rasa.app.feature.common

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.rasa.app.core.database.entity.HabitCategory
import com.rasa.app.core.design.RasaPalette
import kotlinx.coroutines.launch

/** انتخاب دسته‌بندی دلخواه (یا بدون دسته) و ساخت دسته جدید در همان‌جا */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryPicker(
    categories: List<HabitCategory>, selectedId: Long?, onSelect: (Long?) -> Unit,
    onAdd: suspend (name: String, color: Int) -> Long?
) {
    val scope = rememberCoroutineScope()
    var newName by remember { mutableStateOf("") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text("دسته‌بندی", style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = selectedId == null, onClick = { onSelect(null) }, label = { Text("بدون دسته") })
            categories.forEach { c ->
                FilterChip(selected = c.id == selectedId, onClick = { onSelect(c.id) }, label = { Text(c.name) })
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = newName, onValueChange = { newName = it }, singleLine = true,
                label = { Text("دسته‌بندی جدید") }, modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(enabled = newName.isNotBlank(), onClick = {
                val n = newName
                scope.launch {
                    val id = onAdd(n, RasaPalette.colors[categories.size % RasaPalette.colors.size])
                    if (id != null) { onSelect(id); newName = "" }
                }
            }) { Text("افزودن") }
        }
    }
}

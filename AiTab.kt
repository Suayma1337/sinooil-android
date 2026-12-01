package com.example.startupazs

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiTab(vm: GasViewModel, onShowOnMap: (Station) -> Unit) {
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }

    val typingKey = (vm.messages.lastOrNull()?.text?.length ?: 0) / 40
    LaunchedEffect(vm.messages.size, vm.isThinking, typingKey) {
        val last = vm.messages.size - 1 + (if (vm.isThinking) 1 else 0)
        listState.scrollToItem(last.coerceAtLeast(0))
    }

    Column(
        Modifier
            .fillMaxSize()
            .statusBarsPadding()
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            shape = RoundedCornerShape(20.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primary)
        ) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.AutoAwesome, null, tint = Color.White, modifier = Modifier.size(30.dp))
                Spacer(Modifier.width(12.dp))
                Column {
                    Text("ИИ-помощник", color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(vm.locationLabel, color = Color.White.copy(alpha = 0.9f), fontSize = 12.sp)
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(listOf("Газ", "АИ-92", "АИ-95", "АИ-98", "АИ-100", "ДТ")) { f ->
                FilterChip(
                    selected = vm.aiFuel == f,
                    onClick = { vm.aiFuel = f },
                    label = { Text(f) }
                )
            }
        }

        Column(Modifier.padding(horizontal = 16.dp)) {
            Text("Объём: ${vm.aiLiters} л", fontSize = 13.sp, color = Color.Gray)
            Slider(
                value = vm.aiLiters.toFloat(),
                onValueChange = { vm.aiLiters = it.toInt() },
                valueRange = 5f..80f
            )
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(
                listOf(
                    "Где ближайшая заправка?",
                    "Где дешевле всего?",
                    "Какая с лучшим рейтингом?",
                    "Подбери оптимальный вариант",
                    "Где нет очереди?",
                    "Сколько стоит заправка?",
                    "Где электрозарядка?",
                    "Мои бонусы",
                    "Сколько я потратил?",
                    "Что ты умеешь?"
                )
            ) { q ->
                AssistChip(onClick = { vm.ask(q) }, label = { Text(q) })
            }
        }

        LazyColumn(
            state = listState,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            contentPadding = PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(vm.messages) { msg -> ChatBubble(msg, onShowOnMap) }
            if (vm.isThinking) {
                item { Text("ИИ думает…", color = Color.Gray, fontSize = 13.sp) }
            }
        }

        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = input,
                onValueChange = { input = it },
                modifier = Modifier.weight(1f),
                placeholder = { Text("Например: где дешевле АИ-95?") },
                singleLine = true,
                shape = RoundedCornerShape(16.dp)
            )
            Spacer(Modifier.width(8.dp))
            FilledIconButton(
                onClick = {
                    vm.ask(input)
                    input = ""
                },
                enabled = input.isNotBlank() && !vm.isReplying
            ) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Отправить")
            }
        }
    }
}

@Composable
fun ChatBubble(msg: ChatMsg, onShowOnMap: (Station) -> Unit) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = if (msg.fromUser) Alignment.End else Alignment.Start
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = if (msg.fromUser) MaterialTheme.colorScheme.primary
            else MaterialTheme.colorScheme.surfaceVariant,
            modifier = Modifier.widthIn(max = 320.dp)
        ) {
            Text(
                msg.text,
                modifier = Modifier.padding(12.dp),
                color = if (msg.fromUser) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        msg.recs.forEachIndexed { i, r ->
            Spacer(Modifier.height(8.dp))
            RecCard(index = i + 1, r = r, onShowOnMap = onShowOnMap)
        }
    }
}

@Composable
fun RecCard(index: Int, r: Rec, onShowOnMap: (Station) -> Unit) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(32.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center
            ) {
                Text("$index", color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("${r.station.name} · ${r.station.address}", fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    RatingBadge(r.station.rating, r.station.reviews)
                    Spacer(Modifier.width(10.dp))
                    Text(kmText(r.distKm), fontSize = 13.sp)
                }
                Text(
                    "${r.fuel.name}: ${r.fuel.pricePerUnit} ₸/л · за ${r.liters} л = ${r.fuelCost} ₸",
                    fontSize = 13.sp
                )
                Text("С дорогой туда-обратно ≈ ${r.tripCost} ₸", fontSize = 12.sp, color = Color.Gray)
                Text(
                    "Очередь: ${r.station.queueLength} (~${r.station.queueLength * 3} мин)",
                    fontSize = 12.sp, color = Color.Gray
                )
            }
            Spacer(Modifier.width(8.dp))
            Button(
                onClick = { onShowOnMap(r.station) },
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 10.dp)
            ) { Text("Маршрут", fontSize = 12.sp) }
        }
    }
}

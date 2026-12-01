package com.example.startupazs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.Directions
import androidx.compose.material.icons.filled.EvStation
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Place
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun StationSheet(
    station: Station,
    distanceKm: Double?,
    hasTicket: Boolean,
    isFavorite: Boolean,
    carLine: String?,
    onToggleFav: () -> Unit,
    onRoute: () -> Unit,
    onTake: (Fuel, Int) -> Unit
) {
    var chosenFuel by remember(station.id) { mutableStateOf<Fuel?>(null) }
    var amount by remember(station.id) { mutableStateOf(20f) }

    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    if (station.isGasOnly) "${station.name} · газ" else station.name,
                    fontSize = 22.sp, fontWeight = FontWeight.Bold,
                    color = if (station.isOurBrand) SinoRed else SinoGraphite
                )
                Text(station.address, color = Color.Gray)
            }
            IconButton(onClick = onToggleFav) {
                Icon(
                    if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder,
                    contentDescription = "В избранное",
                    tint = if (isFavorite) SinoRed else Color.Gray,
                    modifier = Modifier.size(28.dp)
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            RatingBadge(station.rating, station.reviews)
            if (distanceKm != null) {
                Spacer(Modifier.width(12.dp))
                Icon(Icons.Default.Place, null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(2.dp))
                Text("${kmText(distanceKm)} от вас", fontSize = 13.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.People, null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(4.dp))
            Text("В очереди сейчас: ${station.queueLength}")
        }
        Spacer(Modifier.height(12.dp))
        Text("Топливо", fontWeight = FontWeight.SemiBold)
        Text(
            "Адрес и сеть - реальные (OpenStreetMap). Цены, остатки и очередь - ориентировочные (демо).",
            fontSize = 11.sp, color = Color.Gray
        )
        Spacer(Modifier.height(6.dp))

        LazyColumn(Modifier.heightIn(max = 260.dp)) {
            items(station.fuels) { fuel ->
                val selected = chosenFuel?.name == fuel.name
                val available = fuel.stock > 0
                Card(
                    onClick = { if (available) chosenFuel = fuel },
                    enabled = available,
                    colors = CardDefaults.cardColors(
                        containerColor = if (selected) SinoPink else MaterialTheme.colorScheme.surfaceVariant
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                ) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("${fuel.name}  (${fuel.type})", fontWeight = FontWeight.Bold)
                            Text(
                                if (available) "Осталось: ${fuel.stock} ${fuel.unit}" else "Нет в наличии",
                                color = if (available) Color(0xFF1B7F3B) else Color.Red,
                                fontSize = 13.sp
                            )
                        }
                        Text("${fuel.pricePerUnit} ₸/${fuel.unit}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                }
            }
        }

        val fuel = chosenFuel
        if (fuel != null) {
            val max = minOf(fuel.stock, 100).toFloat().coerceAtLeast(1f)
            if (amount > max) amount = max
            Spacer(Modifier.height(12.dp))
            Text("Сколько ${fuel.unit}: ${amount.toInt()}  ·  Итого: ${amount.toInt() * fuel.pricePerUnit} ₸")
            Slider(value = amount, onValueChange = { amount = it }, valueRange = 1f..max)
        }

        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onRoute,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Directions, null)
            Spacer(Modifier.width(8.dp))
            Text("Маршрут (навигация)")
        }
        Spacer(Modifier.height(8.dp))
        if (carLine != null && !hasTicket) {
            Text("Талон будет оформлен на авто: $carLine", fontSize = 12.sp, color = Color.Gray)
            Spacer(Modifier.height(4.dp))
        }
        Button(
            onClick = { fuel?.let { onTake(it, amount.toInt()) } },
            enabled = fuel != null && !hasTicket,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.ConfirmationNumber, null)
            Spacer(Modifier.width(8.dp))
            Text(
                when {
                    hasTicket -> "У вас уже есть талон"
                    fuel == null -> "Выберите топливо"
                    else -> "Занять очередь (взять талон)"
                }
            )
        }
    }
}

@Composable
fun ChargerSheet(charger: Charger, distanceKm: Double?, onRoute: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .padding(bottom = 28.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.EvStation, null, tint = Color(0xFF0288D1), modifier = Modifier.size(30.dp))
            Spacer(Modifier.width(8.dp))
            Text(charger.name, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        }
        Text(charger.address, color = Color.Gray)
        if (distanceKm != null) {
            Spacer(Modifier.height(4.dp))
            Text("${kmText(distanceKm)} от вас", fontSize = 13.sp)
        }
        Spacer(Modifier.height(12.dp))
        Text("Мощность: до ${charger.powerKw} кВт", fontWeight = FontWeight.SemiBold)
        Text("Разъёмы: ${charger.connectors}")
        Text("Цена: ~${charger.pricePerKwh} ₸/кВт·ч")
        Text(
            "Свободно: ${charger.freePorts} из ${charger.totalPorts}",
            color = if (charger.freePorts > 0) Color(0xFF1B7F3B) else Color.Red,
            fontWeight = FontWeight.SemiBold
        )
        Spacer(Modifier.height(6.dp))
        Text(
            "Место и сеть - реальные (OpenStreetMap). Цена, свободные порты и мощность (если оператор её не указал) - ориентировочные, уточняйте в приложении оператора.",
            fontSize = 12.sp, color = Color.Gray
        )
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = onRoute,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp)
        ) {
            Icon(Icons.Default.Directions, null)
            Spacer(Modifier.width(8.dp))
            Text("Маршрут (навигация)")
        }
    }
}

@Composable
fun TicketDialog(
    ticket: Ticket,
    onClose: () -> Unit,
    onCancel: () -> Unit,
    onFinish: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onClose,
        icon = { Icon(Icons.Default.ConfirmationNumber, null) },
        title = { Text("Талон №${ticket.number}", fontWeight = FontWeight.Bold) },
        text = {
            Column {
                Text(ticket.stationName, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(6.dp))
                if (ticket.plate.isNotBlank()) {
                    Text("Авто: ${ticket.carMake} · ${ticket.plate}")
                }
                Text("Топливо: ${ticket.fuelName}")
                Text("Количество: ${ticket.amount} ${ticket.unit}")
                Text("К оплате: ${ticket.totalPrice} ₸")
                Text("Бонус после заправки: +${ticket.totalPrice / 100}")
                Spacer(Modifier.height(10.dp))
                if (ticket.ahead == 0) {
                    Text(
                        "Ваша очередь! Подъезжайте к колонке.",
                        color = Color(0xFF1B7F3B),
                        fontWeight = FontWeight.Bold
                    )
                } else {
                    Text("Перед вами: ${ticket.ahead} чел.", fontWeight = FontWeight.Bold)
                    Text("Ожидание: ~${ticket.ahead * 3} мин")
                }
            }
        },
        confirmButton = {
            if (ticket.ahead == 0) {
                TextButton(onClick = onFinish) { Text("Заправился") }
            } else {
                TextButton(onClick = onClose) { Text("Закрыть") }
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel) { Text("Отменить талон", color = Color.Red) }
        }
    )
}

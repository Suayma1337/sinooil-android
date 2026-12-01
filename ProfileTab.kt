package com.example.startupazs

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.material.icons.filled.Cancel
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ProfileTab(vm: GasViewModel, onRoute: (Station) -> Unit) {
    var section by remember { mutableStateOf(0) }
    val titles = listOf("Бонусы", "Машины", "Плюшки", "История", "Избранное", "Расходы", "Аккаунт")
    val totalPoints = vm.bonusAccount?.balance ?: vm.cards.sumOf { it.points }
    val level = vm.bonusAccount?.level ?: tierOf(totalPoints)
    val u = vm.user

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
                    .padding(18.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    Modifier
                        .size(56.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.25f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Person, null, tint = Color.White, modifier = Modifier.size(32.dp))
                }
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(
                        u?.name ?: "Мой профиль",
                        color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold
                    )
                    if (u != null && u.plate.isNotBlank()) {
                        Text(
                            "${u.carMake} · ${u.plate}" + if (vm.cars.size > 1) "  (+${vm.cars.size - 1})" else "",
                            color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp
                        )
                    }
                    Text("$level · $totalPoints бонусов", color = Color.White.copy(alpha = 0.9f))
                    Text(
                        "Заправок: ${vm.fuelStats?.fills ?: vm.history.count { it.done }}",
                        color = Color.White.copy(alpha = 0.9f),
                        fontSize = 13.sp
                    )
                }
            }
        }

        ScrollableTabRow(
            selectedTabIndex = section,
            edgePadding = 8.dp,
            containerColor = Color.White,
            contentColor = SinoRed
        ) {
            titles.forEachIndexed { i, title ->
                Tab(selected = section == i, onClick = { section = i }, text = { Text(title) })
            }
        }

        when (section) {
            0 -> BonusSection(vm)
            1 -> CarsSection(vm)
            2 -> PerksSection(vm)
            3 -> HistorySection(vm)
            4 -> FavoritesSection(vm, onRoute)
            5 -> SpendingSection(vm)
            else -> AccountSection(vm)
        }
    }
}

@Composable
fun BonusSection(vm: GasViewModel) {
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(vm.cards) { card ->
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color(card.color)),
                elevation = CardDefaults.cardElevation(4.dp)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(18.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(card.brand, color = Color.White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Star, null, tint = SinoYellow, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                "Уровень ${vm.bonusAccount?.level ?: tierOf(card.points)}",
                                color = Color.White.copy(alpha = 0.9f),
                                fontSize = 13.sp
                            )
                        }
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${card.points}", color = Color.White, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text("бонусов", color = Color.White.copy(alpha = 0.9f), fontSize = 13.sp)
                    }
                }
            }
        }
        vm.bonusAccount?.let { b ->
            item {
                val next = when (b.level) {
                    "Bronze" -> "Silver" to 1000
                    "Silver" -> "Gold" to 3000
                    else -> null
                }
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Бонусный счёт", fontWeight = FontWeight.SemiBold)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            StatItem("Начислено всего", "+${b.earned}")
                            StatItem("Потрачено", "−${b.spent}")
                        }
                        if (next != null) {
                            val (name, need) = next
                            val share = (b.earned.toFloat() / need).coerceIn(0f, 1f)
                            Text(
                                "До уровня $name: ещё ${(need - b.earned).coerceAtLeast(0)} бонусов",
                                fontSize = 13.sp, color = Color.Gray
                            )
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .height(8.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .background(Color(0xFFE0E0E0))
                            ) {
                                Box(
                                    Modifier
                                        .fillMaxWidth(share.coerceAtLeast(0.02f))
                                        .fillMaxHeight()
                                        .background(SinoRed)
                                )
                            }
                        } else {
                            Text("У вас максимальный уровень Gold", fontSize = 13.sp, color = Color(0xFF1B7F3B))
                        }
                    }
                }
            }
        }
        item {
            Text(
                "1 бонус = за каждые 100 ₸ заправки. Уровень зависит от всех начисленных бонусов: " +
                        "Silver - от 1000, Gold - от 3000.",
                color = Color.Gray,
                fontSize = 13.sp,
                modifier = Modifier.padding(4.dp)
            )
        }
    }
}

// ----- машины пользователя (таблица cars) -----

@Composable
fun CarsSection(vm: GasViewModel) {
    var plate by remember { mutableStateOf("") }
    var make by remember { mutableStateOf("") }
    var model by remember { mutableStateOf("") }
    var year by remember { mutableStateOf("") }
    var primary by remember { mutableStateOf(false) }
    var toDelete by remember { mutableStateOf<Car?>(null) }

    val plateOk = isValidPlate(plate)
    val yearVal = year.toIntOrNull()
    val yearOk = year.isBlank() || (yearVal != null && yearVal in 1950..2100)
    val canAdd = plateOk && make.trim().length >= 2 && yearOk && !vm.carLoading && vm.cars.size < 5

    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        if (vm.cars.isEmpty()) {
            item {
                Text(
                    "Машин пока нет. Добавьте машину - на основную оформляются талоны.",
                    color = Color.Gray, textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(12.dp)
                )
            }
        }
        items(vm.cars, key = { it.id }) { car ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(
                    containerColor = if (car.isPrimary) SinoPink else MaterialTheme.colorScheme.surfaceVariant
                )
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.DirectionsCar, null, tint = if (car.isPrimary) SinoRed else SinoGraphite)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(car.plate, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            listOfNotNull(car.make, car.model.ifBlank { null }, car.year?.toString()).joinToString(" · "),
                            fontSize = 13.sp, color = Color.Gray
                        )
                        if (car.isPrimary) {
                            Text("Основная · талоны оформляются на неё", fontSize = 12.sp, color = SinoRed)
                        } else {
                            TextButton(
                                onClick = { vm.setPrimaryCar(car.id) },
                                enabled = !vm.carLoading,
                                contentPadding = PaddingValues(0.dp)
                            ) { Text("Сделать основной", fontSize = 13.sp) }
                        }
                    }
                    IconButton(onClick = { toDelete = car }, enabled = !vm.carLoading) {
                        Icon(Icons.Default.Delete, "Удалить машину", tint = Color.Gray)
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                elevation = CardDefaults.cardElevation(2.dp)
            ) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (vm.cars.size >= 5) "Можно добавить не больше 5 машин" else "Добавить машину",
                        fontWeight = FontWeight.SemiBold
                    )
                    OutlinedTextField(
                        value = plate, onValueChange = { plate = it.uppercase().take(12) },
                        label = { Text("Госномер (например 123ABC02)") },
                        isError = plate.isNotBlank() && !plateOk,
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = make, onValueChange = { make = it.take(40) },
                        label = { Text("Марка (Toyota, Kia …)") },
                        singleLine = true, modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = model, onValueChange = { model = it.take(40) },
                            label = { Text("Модель") },
                            singleLine = true, modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = year, onValueChange = { year = it.filter(Char::isDigit).take(4) },
                            label = { Text("Год") },
                            isError = !yearOk,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true, modifier = Modifier.width(100.dp)
                        )
                    }
                    if (vm.cars.isNotEmpty()) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(checked = primary, onCheckedChange = { primary = it })
                            Text("Сделать основной", fontSize = 14.sp)
                        }
                    }
                    Button(
                        onClick = {
                            vm.addCar(normalizePlate(plate), make.trim(), model.trim(), yearVal, primary) {
                                plate = ""; make = ""; model = ""; year = ""; primary = false
                            }
                        },
                        enabled = canAdd,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Icon(Icons.Default.Add, null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (vm.carLoading) "Сохраняем…" else "Добавить")
                    }
                }
            }
        }
    }

    toDelete?.let { car ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Удалить машину?") },
            text = {
                Text(
                    "${car.plate} · ${car.make}" +
                            (if (car.isPrimary && vm.cars.size > 1) "\nОсновной станет другая ваша машина." else "") +
                            "\nИстория заправок останется."
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.deleteCar(car.id); toDelete = null }) { Text("Удалить", color = Color.Red) }
            },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Отмена") } }
        )
    }
}

@Composable
fun PerksSection(vm: GasViewModel) {
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(vm.perks) { perk ->
            val card = vm.cards.firstOrNull { it.brand == perk.brand }
            val have = card?.points ?: 0
            val canBuy = have >= perk.cost
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(Color(card?.color ?: 0xFF888888)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Default.CardGiftcard, null, tint = Color.White)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(perk.title, fontWeight = FontWeight.Bold)
                        Text("${perk.brand} · ${perk.description}", fontSize = 13.sp, color = Color.Gray)
                        Text(
                            "${perk.cost} бонусов (у вас $have)",
                            fontSize = 13.sp,
                            color = if (canBuy) Color(0xFF1B7F3B) else Color.Red
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = { vm.redeem(perk) },
                        enabled = canBuy,
                        shape = RoundedCornerShape(12.dp)
                    ) { Text("Взять") }
                }
            }
        }
    }
}

@Composable
fun HistorySection(vm: GasViewModel) {
    if (vm.history.isEmpty()) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text("История пока пуста", color = Color.Gray)
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(vm.history) { h ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        if (h.done) Icons.Default.CheckCircle else Icons.Default.Cancel,
                        null,
                        tint = if (h.done) Color(0xFF1B7F3B) else Color.Red
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${h.stationName} · ${h.fuelName}", fontWeight = FontWeight.Bold)
                        Text("${h.amount} ${h.unit} · ${h.date}", fontSize = 13.sp, color = Color.Gray)
                        Text(
                            if (h.done) "Заправлено" else "Талон отменён",
                            fontSize = 13.sp,
                            color = if (h.done) Color(0xFF1B7F3B) else Color.Red
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text("${h.total} ₸", fontWeight = FontWeight.Bold)
                        if (h.done) Text("+${h.bonus} бонусов", fontSize = 12.sp, color = Color(0xFF1B7F3B))
                    }
                }
            }
        }
    }
}

// ----- избранные АЗС -----

@Composable
fun FavoritesSection(vm: GasViewModel, onRoute: (Station) -> Unit) {
    val favs = vm.stations.filter { it.id in vm.favorites }
    if (favs.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text(
                "Избранных АЗС пока нет.\nОткройте карточку АЗС на карте и нажмите ♥",
                color = Color.Gray, textAlign = TextAlign.Center
            )
        }
        return
    }
    LazyColumn(
        contentPadding = PaddingValues(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        items(favs) { s ->
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(onClick = { vm.toggleFavorite(s.id) }) {
                        Icon(Icons.Default.Favorite, "Убрать из избранного", tint = SinoRed)
                    }
                    Column(Modifier.weight(1f)) {
                        Text("${s.name} · ${s.address}", fontWeight = FontWeight.Bold)
                        RatingBadge(s.rating, s.reviews)
                        Text(
                            if (s.isOpen) "Очередь: ${s.queueLength} (~${s.queueLength * 3} мин)" else "Сейчас закрыта",
                            fontSize = 12.sp, color = if (s.isOpen) Color.Gray else Color.Red
                        )
                        vm.distanceTo(s)?.let { Text(kmText(it) + " от вас", fontSize = 12.sp, color = Color.Gray) }
                    }
                    if (s.isOpen) {
                        Button(
                            onClick = { onRoute(s) },
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp)
                        ) { Text("Маршрут", fontSize = 12.sp) }
                    }
                }
            }
        }
    }
}

// ----- расходы на топливо -----

@Composable
fun SpendingSection(vm: GasViewModel) {
    val done = vm.history.filter { it.done }
    if (done.isEmpty()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Заправок пока нет - после первой появится статистика", color = Color.Gray, textAlign = TextAlign.Center)
        }
        return
    }
    val spent = done.sumOf { it.total }
    val liters = done.sumOf { it.amount }
    val bonus = done.sumOf { it.bonus }
    val avg = if (liters > 0) spent.toDouble() / liters else 0.0
    val last = done.take(6).reversed()
    val maxT = (last.maxOfOrNull { it.total } ?: 1).coerceAtLeast(1)
    val byFuel = done.groupBy { it.fuelName }
        .map { it.key to it.value.sumOf { x -> x.total } }
        .sortedByDescending { it.second }
    val cons = estimateConsumption(vm.user?.carMake ?: "")

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatItem("Потрачено", "$spent ₸")
                    StatItem("Заправлено", "$liters л")
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    StatItem("Средняя цена", "${avg.roundToInt()} ₸/л")
                    StatItem("Бонусов получено", "+$bonus")
                }
            }
        }

        Text("Последние заправки", fontWeight = FontWeight.SemiBold)
        Row(
            Modifier
                .fillMaxWidth()
                .height(160.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.Bottom
        ) {
            last.forEach { h ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${h.total}", fontSize = 10.sp, color = Color.Gray)
                    Spacer(Modifier.height(2.dp))
                    Box(
                        Modifier
                            .width(30.dp)
                            .height((100f * h.total / maxT).coerceAtLeast(6f).dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.primary)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(h.date.take(5), fontSize = 10.sp, color = Color.Gray)
                }
            }
        }

        Text("По видам топлива", fontWeight = FontWeight.SemiBold)
        byFuel.forEach { (name, sum) ->
            val share = sum.toFloat() / spent.coerceAtLeast(1)
            Column {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(name, fontSize = 14.sp)
                    Text("$sum ₸ · ${(share * 100).roundToInt()}%", fontSize = 13.sp, color = Color.Gray)
                }
                Spacer(Modifier.height(4.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color(0xFFE0E0E0))
                ) {
                    Box(
                        Modifier
                            .fillMaxWidth(share.coerceIn(0.02f, 1f))
                            .fillMaxHeight()
                            .background(MaterialTheme.colorScheme.primary)
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = SinoLight)
        ) {
            Column(Modifier.padding(14.dp)) {
                Text("Стоимость 100 км на вашей машине", fontWeight = FontWeight.SemiBold)
                Text(
                    "≈ ${(cons * avg).roundToInt()} ₸ (расход ${f1(cons)} л/100 км" +
                            (vm.user?.let { ", ${it.carMake}" } ?: "") + ")",
                    fontSize = 14.sp
                )
            }
        }
        Text(
            "История хранится на сервере; новые заправки добавляются автоматически.",
            fontSize = 12.sp, color = Color.Gray
        )
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
fun StatItem(label: String, value: String) {
    Column {
        Text(label, fontSize = 12.sp, color = Color.Gray)
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold)
    }
}

// ----- Аккаунт: данные, редактирование, выход -----

@Composable
fun AccountSection(vm: GasViewModel) {
    val ctx = LocalContext.current
    val u = vm.user ?: return
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(u.name, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (vm.email.isNotBlank()) Text(vm.email, fontSize = 14.sp, color = Color.Gray)
                Text("ИИН: ${maskIin(u.iin)}", fontSize = 14.sp, color = Color.Gray)
                Text(
                    if (u.plate.isNotBlank()) "Основная машина: ${u.carMake} · ${u.plate}" else "Машина не добавлена",
                    fontSize = 14.sp
                )
                if (vm.cars.size > 1) Text("Всего машин: ${vm.cars.size} (вкладка «Машины»)", fontSize = 13.sp, color = Color.Gray)
            }
        }
        Text("Изменить данные", fontWeight = FontWeight.SemiBold)
        AuthForm(
            initial = u, lockIin = true, button = "Сохранить",
            loading = vm.authLoading,
            onSubmit = {
                vm.updateProfile(it) {
                    Toast.makeText(ctx, "Данные сохранены", Toast.LENGTH_SHORT).show()
                }
            }
        )
        vm.authError?.let { Text(it, color = Color.Red, fontSize = 13.sp) }
        OutlinedButton(
            onClick = { vm.logout() },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text("Выйти из аккаунта", color = SinoRed) }
        Spacer(Modifier.height(8.dp))
    }
}

package com.example.startupazs

import android.Manifest
import android.content.pm.PackageManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import kotlinx.coroutines.delay

/** Корень приложения: вход или главный экран */
@Composable
fun OnlineGasApp(vm: GasViewModel = viewModel()) {
    val ctx = LocalContext.current
    // до первого кадра: сохранённая сессия загружается сразу (повторные вызовы сразу выходят - идемпотентно)
    vm.attachStorage(ctx.applicationContext)

    // сообщения об ошибках сервера показываем всплывающей подсказкой
    LaunchedEffect(vm.toastMessage) {
        vm.toastMessage?.let {
            Toast.makeText(ctx, it, Toast.LENGTH_LONG).show()
            vm.toastMessage = null
        }
    }

    if (vm.user == null) {
        AuthScreen(
            loading = vm.authLoading,
            error = vm.authError,
            onLogin = { e, p -> vm.signIn(e, p) },
            onRegister = { e, p, prof -> vm.register(e, p, prof) }
        )
    } else {
        MainApp(vm)
    }
}

@Composable
fun MainApp(vm: GasViewModel) {
    var tab by remember { mutableStateOf(0) }
    val ctx = LocalContext.current

    val fetchLocation: () -> Unit = {
        requestLocation(
            ctx,
            onResult = { lat, lon -> vm.onLocation(lat, lon) },
            onFail = { vm.useDemoLocation() }
        )
    }
    val permLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result.values.any { it }) fetchLocation() else vm.useDemoLocation()
    }
    val locate: () -> Unit = {
        val fine = ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(
            ctx, Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
        if (fine || coarse) fetchLocation()
        else permLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }
    LaunchedEffect(Unit) {
        locate()
        delay(8000)
        vm.useDemoLocation()
    }

    Scaffold(
        bottomBar = {
            NavigationBar(containerColor = Color.White) {
                val c = NavigationBarItemDefaults.colors(
                    selectedIconColor = Color.White,
                    selectedTextColor = SinoRed,
                    indicatorColor = SinoRed,
                    unselectedIconColor = SinoGraphite,
                    unselectedTextColor = SinoGraphite
                )
                NavigationBarItem(
                    selected = tab == 0, onClick = { tab = 0 }, colors = c,
                    icon = { Icon(Icons.Default.Map, null) }, label = { Text("Карта") }
                )
                NavigationBarItem(
                    selected = tab == 1, onClick = { tab = 1 }, colors = c,
                    icon = { Icon(Icons.Default.AutoAwesome, null) }, label = { Text("ИИ") }
                )
                NavigationBarItem(
                    selected = tab == 2, onClick = { tab = 2 }, colors = c,
                    icon = { Icon(Icons.Default.Person, null) }, label = { Text("Профиль") }
                )
            }
        }
    ) { inner ->
        Box(Modifier.padding(inner)) {
            when (tab) {
                0 -> MapTab(vm, onLocate = locate)
                1 -> AiTab(vm, onShowOnMap = { s ->
                    vm.routeTo(s, navigate = true)
                    tab = 0
                })
                else -> ProfileTab(vm, onRoute = { s ->
                    vm.routeTo(s, navigate = true)
                    tab = 0
                })
            }
        }

        vm.redeemMessage?.let { msg ->
            AlertDialog(
                onDismissRequest = { vm.redeemMessage = null },
                icon = { Icon(Icons.Default.CardGiftcard, null) },
                title = { Text("Плюшка получена!") },
                text = { Text(msg) },
                confirmButton = { TextButton(onClick = { vm.redeemMessage = null }) { Text("Ок") } }
            )
        }

        vm.ratingStationId?.let { id ->
            val s = vm.stations.firstOrNull { it.id == id }
            if (s != null) {
                RateDialog(
                    stationName = "${s.name}, ${s.address}",
                    onSubmit = { stars -> vm.rateStation(id, stars) },
                    onSkip = { vm.ratingStationId = null }
                )
            }
        }
    }
}

@Composable
fun RateDialog(stationName: String, onSubmit: (Int) -> Unit, onSkip: () -> Unit) {
    var stars by remember { mutableStateOf(5) }
    AlertDialog(
        onDismissRequest = onSkip,
        title = { Text("Оцените АЗС") },
        text = {
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
                Text(stationName)
                Spacer(Modifier.height(8.dp))
                Row {
                    (1..5).forEach { i ->
                        IconButton(onClick = { stars = i }) {
                            Icon(
                                if (i <= stars) Icons.Default.Star else Icons.Default.StarBorder,
                                null,
                                tint = SinoYellow,
                                modifier = Modifier.size(34.dp)
                            )
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = { onSubmit(stars) }) { Text("Отправить") } },
        dismissButton = { TextButton(onClick = onSkip) { Text("Пропустить") } }
    )
}

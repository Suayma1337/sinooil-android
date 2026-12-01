package com.example.startupazs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Pin
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

fun isValidEmail(e: String): Boolean = android.util.Patterns.EMAIL_ADDRESS.matcher(e.trim()).matches()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AuthScreen(
    loading: Boolean,
    error: String?,
    onLogin: (String, String) -> Unit,
    onRegister: (String, String, UserProfile) -> Unit
) {
    var mode by remember { mutableStateOf(0) }          // 0 - вход, 1 - регистрация
    var email by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var tried by remember { mutableStateOf(false) }

    val emailOk = isValidEmail(email)
    val passOk = password.length >= 6

    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(Modifier.height(24.dp))
        SinoLogo(height = 64.dp)
        Spacer(Modifier.height(10.dp))
        Text("Алматы", fontSize = 16.sp, color = SinoGraphite, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(4.dp))
        Text(
            "Войдите, чтобы занимать очередь, копить бонусы и получать подсказки ИИ под вашу машину",
            color = Color.Gray, fontSize = 14.sp, textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(16.dp))
        TabRow(selectedTabIndex = mode) {
            Tab(selected = mode == 0, onClick = { mode = 0; tried = false }, text = { Text("Вход") })
            Tab(selected = mode == 1, onClick = { mode = 1; tried = false }, text = { Text("Регистрация") })
        }
        Spacer(Modifier.height(16.dp))

        if (mode == 0) {
            EmailPasswordFields(
                email, { email = it }, password, { password = it },
                showErrors = tried, emailOk = emailOk, passOk = passOk
            )
            Spacer(Modifier.height(12.dp))
            Button(
                onClick = {
                    tried = true
                    if (emailOk && passOk) onLogin(email.trim(), password)
                },
                enabled = !loading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                shape = RoundedCornerShape(14.dp)
            ) { Text(if (loading) "Подождите…" else "Войти") }
        } else {
            AuthForm(
                initial = null, lockIin = false, button = "Зарегистрироваться",
                loading = loading,
                extraOk = emailOk && passOk,
                extra = { showErrors ->
                    EmailPasswordFields(
                        email, { email = it }, password, { password = it },
                        showErrors = showErrors, emailOk = emailOk, passOk = passOk
                    )
                },
                onSubmit = { onRegister(email.trim(), password, it) }
            )
        }

        if (error != null) {
            Spacer(Modifier.height(10.dp))
            Text(error, color = Color.Red, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
        Spacer(Modifier.height(12.dp))
        Text(
            "Аккаунт и данные хранятся в облаке (Supabase) и защищены паролем. " +
                    "Демо-версия: проверка ИИН не обращается к госбазам.",
            color = Color.Gray, fontSize = 12.sp, textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun EmailPasswordFields(
    email: String,
    onEmail: (String) -> Unit,
    password: String,
    onPassword: (String) -> Unit,
    showErrors: Boolean,
    emailOk: Boolean,
    passOk: Boolean
) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            value = email,
            onValueChange = { onEmail(it.take(80)) },
            label = { Text("Email") },
            singleLine = true,
            isError = showErrors && !emailOk,
            supportingText = { if (showErrors && !emailOk) Text("Введите корректный email") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            leadingIcon = { Icon(Icons.Default.Email, null) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password,
            onValueChange = { onPassword(it.take(64)) },
            label = { Text("Пароль (минимум 6 символов)") },
            singleLine = true,
            isError = showErrors && !passOk,
            supportingText = { if (showErrors && !passOk) Text("Пароль: минимум 6 символов") },
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            leadingIcon = { Icon(Icons.Default.Lock, null) },
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun AuthForm(
    initial: UserProfile?,
    lockIin: Boolean,
    button: String,
    loading: Boolean = false,
    extraOk: Boolean = true,
    extra: (@Composable (Boolean) -> Unit)? = null,
    onSubmit: (UserProfile) -> Unit
) {
    var iin by remember(initial) { mutableStateOf(initial?.iin ?: "") }
    var name by remember(initial) { mutableStateOf(initial?.name ?: "") }
    var plate by remember(initial) { mutableStateOf(initial?.plate ?: "") }
    var car by remember(initial) { mutableStateOf(initial?.carMake ?: "") }
    var tried by remember { mutableStateOf(false) }

    val iinOk = isValidIin(iin)
    val nameOk = name.trim().length >= 2
    val plateOk = isValidPlate(plate)
    val carOk = car.trim().length >= 2

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        extra?.invoke(tried)
        OutlinedTextField(
            value = iin,
            onValueChange = { v -> iin = v.filter { it.isDigit() }.take(12) },
            label = { Text("ИИН (12 цифр)") },
            singleLine = true,
            enabled = !lockIin,
            isError = tried && !iinOk,
            supportingText = { if (tried && !iinOk) Text("ИИН: 12 цифр, первые 6 - дата рождения ГГММДД") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            leadingIcon = { Icon(Icons.Default.Badge, null) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = name,
            onValueChange = { name = it.take(40) },
            label = { Text("Имя") },
            singleLine = true,
            isError = tried && !nameOk,
            supportingText = { if (tried && !nameOk) Text("Введите имя (минимум 2 буквы)") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            leadingIcon = { Icon(Icons.Default.Person, null) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = plate,
            onValueChange = { v -> plate = normalizePlate(v).take(10) },
            label = { Text("Госномер (например 123ABC02)") },
            singleLine = true,
            isError = tried && !plateOk,
            supportingText = { if (tried && !plateOk) Text("Госномер: буквы и цифры, 5-10 символов") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Characters),
            leadingIcon = { Icon(Icons.Default.Pin, null) },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = car,
            onValueChange = { car = it.take(40) },
            label = { Text("Марка машины (например Toyota Camry)") },
            singleLine = true,
            isError = tried && !carOk,
            supportingText = { if (tried && !carOk) Text("Укажите марку машины") },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
            leadingIcon = { Icon(Icons.Default.DirectionsCar, null) },
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(4.dp))
        Button(
            onClick = {
                tried = true
                if (extraOk && iinOk && nameOk && plateOk && carOk) {
                    onSubmit(UserProfile(iin, name.trim(), normalizePlate(plate), car.trim()))
                }
            },
            enabled = !loading,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(14.dp)
        ) { Text(if (loading) "Подождите…" else button) }
    }
}

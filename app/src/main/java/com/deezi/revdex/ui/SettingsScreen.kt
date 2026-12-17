package com.deezi.revdex.ui

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.deezi.revdex.RevDexApp
import com.deezi.revdex.core.AiIdentify
import com.deezi.revdex.work.ReminderWorker

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(app: RevDexApp, onBack: () -> Unit) {
    val s = app.settings
    val context = LocalContext.current
    var provider by remember { mutableStateOf(s.provider) }
    var key by remember(provider) { mutableStateOf(s.userKey(provider)) }
    var model by remember(provider) { mutableStateOf(s.model(provider)) }
    var autoAi by remember { mutableStateOf(s.autoAi) }

    Scaffold(
        containerColor = Neon.Bg,
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Neon.Bg),
            )
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SectionTitle("AI photo identification (optional)")
            Text(
                "Without AI, RevDex tells the vehicle type on the phone (car, pickup, SUV, ambulance…), reads badges for make and model, and decodes the VIN exactly. " +
                    "With your own API key, a scan that can't read a badge sends one photo to the provider you pick for a make, model and year estimate. " +
                    "Google Gemini has a free tier: make a key at aistudio.google.com with no card. On the free tier Google may use the photos to improve its products. Claude and OpenAI bill each lookup to your key.",
                color = Neon.Muted, fontSize = 13.sp,
            )
            Dropdown("Provider", AiIdentify.Provider.entries.map { it to it.label }, provider, Modifier.fillMaxWidth()) { provider = it }
            OutlinedTextField(
                key, { key = it }, label = { Text("API key") }, singleLine = true,
                visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(),
                supportingText = { Text(if (s.builtInProvider == provider && key.isBlank()) "Using the key built into this app" else provider.keyHint) },
            )
            OutlinedTextField(model, { model = it }, label = { Text("Model") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                supportingText = { Text("Leave as is to use ${provider.defaultModel}. If a model is retired, RevDex switches to a current one by itself.") })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Use AI automatically when no badge is readable", Modifier.weight(1f))
                Switch(autoAi, { autoAi = it })
            }
            Button(onClick = {
                s.provider = provider; s.setApiKey(provider, key); s.setModel(provider, model); s.autoAi = autoAi
                Toast.makeText(context, "Saved", Toast.LENGTH_SHORT).show()
            }) { Text("Save") }
            Text("Keys are stored encrypted on this phone and only sent to the provider you choose.", color = Neon.Muted, fontSize = 12.sp)

            SectionTitle("Reminders")
            Text("RevDex checks your cars about once a day and notifies you when a service is due soon or overdue, by date or by estimated miles. " +
                "On Xiaomi/Redmi/POCO phones, allow Autostart and set Battery saver to \"No restrictions\" for RevDex so the check can run.",
                color = Neon.Muted, fontSize = 13.sp)
            OutlinedButton(onClick = {
                ReminderWorker.runNow(context)
                Toast.makeText(context, "Checking now", Toast.LENGTH_SHORT).show()
            }) { Text("Check reminders now") }

            SectionTitle("About")
            Text("RevDex ${com.deezi.revdex.BuildConfig.VERSION_NAME}", fontSize = 13.sp)
            Text(
                "RevDex is a fan-made car scanner and garage app. It is not affiliated with Rockstar Games or any game. " +
                    "VIN decoding and recalls come from the U.S. NHTSA (vPIC and Recalls APIs). The history report contains only what you log.",
                color = Neon.Muted, fontSize = 12.sp,
            )
        }
    }
}

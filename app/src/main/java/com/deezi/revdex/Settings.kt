package com.deezi.revdex

import android.content.Context
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys
import com.deezi.revdex.core.AiIdentify

/** App settings. API keys live in encrypted storage (Android Keystore) and never leave the phone except to the chosen provider. */
class Settings(context: Context) {
    private val prefs = context.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val secure = runCatching {
        EncryptedSharedPreferences.create(
            "secure_settings",
            MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC),
            context,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
        )
    }.getOrNull()

    /** Provider of the key built into this APK (CI secret), if any. */
    val builtInProvider: AiIdentify.Provider? =
        if (BuildConfig.AI_KEY.isBlank()) null
        else runCatching { AiIdentify.Provider.valueOf(BuildConfig.AI_PROVIDER.trim().uppercase()) }.getOrDefault(AiIdentify.Provider.GEMINI)

    var provider: AiIdentify.Provider
        get() = runCatching { AiIdentify.Provider.valueOf(prefs.getString("provider", null) ?: "") }
            .getOrDefault(builtInProvider ?: AiIdentify.Provider.GEMINI)
        set(v) = prefs.edit().putString("provider", v.name).apply()

    /** Your saved model name, unless it's one that's been shut down; else the built-in or default one. */
    fun model(p: AiIdentify.Provider): String = prefs.getString("model_${p.name}", null)?.takeIf { it.isNotBlank() && it !in AiIdentify.RETIRED }
        ?: BuildConfig.AI_MODEL.takeIf { p == builtInProvider && it.isNotBlank() } ?: p.defaultModel
    /** Saving the default (or nothing) clears the override, so future default updates apply. */
    fun setModel(p: AiIdentify.Provider, m: String) {
        val t = m.trim()
        if (t.isEmpty() || t == p.defaultModel) prefs.edit().remove("model_${p.name}").apply()
        else prefs.edit().putString("model_${p.name}", t).apply()
    }

    /** The key you typed in Settings, else the built-in one for that provider. */
    fun apiKey(p: AiIdentify.Provider): String = userKey(p).ifBlank { if (p == builtInProvider) BuildConfig.AI_KEY else "" }
    fun userKey(p: AiIdentify.Provider): String = secure?.getString("key_${p.name}", null) ?: ""
    fun setApiKey(p: AiIdentify.Provider, key: String) { secure?.edit()?.putString("key_${p.name}", key.trim())?.apply() }

    /** True when the selected provider has a key, so camera scans can fall back to AI. */
    val aiReady: Boolean get() = apiKey(provider).isNotBlank()

    var autoAi: Boolean
        get() = prefs.getBoolean("auto_ai", true)
        set(v) = prefs.edit().putBoolean("auto_ai", v).apply()

    var notificationsAsked: Boolean
        get() = prefs.getBoolean("notif_asked", false)
        set(v) = prefs.edit().putBoolean("notif_asked", v).apply()
}

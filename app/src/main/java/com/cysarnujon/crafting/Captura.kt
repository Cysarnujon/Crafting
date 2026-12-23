package com.cysarnujon.crafting

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import android.view.Display
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.Executors

// Captura automatica assistida: com a acessibilidade ligada, ao navegar no
// aplicativo alvo o Crafting guarda sozinho o print e os textos visiveis de
// cada tela. Nada sai do aparelho.
object Captura {
    private const val PREFS = "captura"
    fun definirAlvo(ctx: Context, pacote: String) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("pacote", pacote).apply()
    fun alvo(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pacote", "") ?: ""
    fun pasta(ctx: Context, pacote: String): File =
        File(ctx.filesDir, "capturas/" + pacote.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { mkdirs() }
    fun ativa(ctx: Context): Boolean {
        val servicos = android.provider.Settings.Secure.getString(
            ctx.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return servicos.contains(ctx.packageName)
    }
}

class ServicoCaptura : AccessibilityService() {
    private var ultimoPacote = ""
    private var ultimaAssinatura = ""
    private var ultimoMomento = 0L
    private val executor = Executors.newSingleThreadExecutor()

    override fun onInterrupt() {}

    override fun onAccessibilityEvent(evento: AccessibilityEvent?) {
        evento ?: return
        if (evento.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            evento.eventType != AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED) return
        val pacote = evento.packageName?.toString() ?: return
        val alvo = Captura.alvo(this)
        if (alvo.isBlank() || pacote != alvo) return
        val agora = System.currentTimeMillis()
        if (agora - ultimoMomento < 1800) return

        val raiz = rootInActiveWindow ?: return
        val textos = mutableListOf<String>()
        coletar(raiz, textos, 0)
        val limpos = textos.map { it.trim() }.filter { it.length in 2..80 }.distinct().take(60)
        if (limpos.isEmpty()) return
        val assinatura = limpos.take(12).joinToString("|")
        if (assinatura == ultimaAssinatura && pacote == ultimoPacote) return
        ultimaAssinatura = assinatura; ultimoPacote = pacote; ultimoMomento = agora

        val pasta = Captura.pasta(this, pacote)
        val carimbo = agora.toString()
        runCatching {
            val registro = JSONObject()
                .put("momento", agora)
                .put("pacote", pacote)
                .put("textos", JSONArray(limpos))
            File(pasta, "tela-$carimbo.json").writeText(registro.toString())
        }
        if (Build.VERSION.SDK_INT >= 30) {
            runCatching {
                takeScreenshot(Display.DEFAULT_DISPLAY, executor, object : TakeScreenshotCallback {
                    override fun onSuccess(resultado: ScreenshotResult) {
                        runCatching {
                            val bitmap = Bitmap.wrapHardwareBuffer(resultado.hardwareBuffer, resultado.colorSpace)
                            if (bitmap != null) {
                                val copia = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                                File(pasta, "tela-$carimbo.png").outputStream().use {
                                    copia.compress(Bitmap.CompressFormat.PNG, 90, it)
                                }
                                copia.recycle(); bitmap.recycle()
                            }
                            resultado.hardwareBuffer.close()
                        }
                    }
                    override fun onFailure(codigo: Int) {}
                })
            }
        }
    }

    private fun coletar(no: AccessibilityNodeInfo?, textos: MutableList<String>, nivel: Int) {
        if (no == null || nivel > 14 || textos.size > 120) return
        no.text?.toString()?.let { textos.add(it) }
        no.contentDescription?.toString()?.let { textos.add(it) }
        for (i in 0 until no.childCount) coletar(no.getChild(i), textos, nivel + 1)
    }
}

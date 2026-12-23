package com.cysarnujon.crafting

import android.accessibilityservice.AccessibilityService
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Button
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors

// Captura automática: com a acessibilidade ligada, navegando no app alvo o
// Crafting guarda sozinho print + textos de cada tela, mesmo em app Flutter
// (onde a árvore de acessibilidade vem quase vazia). Botão flutuante por cima
// do alvo captura na hora. Nada sai do aparelho.
object Captura {
    private const val PREFS = "captura"
    @Volatile var servicoRodando = false
    @Volatile var ultimoEventoPacote = ""
    @Volatile var ultimoEventoMomento = 0L
    @Volatile var ultimaCapturaMomento = 0L
    @Volatile var ultimoErro = ""
    @Volatile var instancia: ServicoCaptura? = null

    fun definirAlvo(ctx: Context, pacote: String) =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("pacote", pacote).apply()
    fun alvo(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("pacote", "") ?: ""
    fun pasta(ctx: Context, pacote: String): File =
        File(ctx.filesDir, "capturas/" + pacote.replace(Regex("[^A-Za-z0-9._-]"), "_")).apply { mkdirs() }
    fun ativa(ctx: Context): Boolean {
        val servicos = android.provider.Settings.Secure.getString(
            ctx.contentResolver, android.provider.Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        return servicos.split(':').any { it.startsWith(ctx.packageName + "/") }
    }
    fun contar(ctx: Context, pacote: String): Pair<Int, Int> {
        if (pacote.isBlank()) return 0 to 0
        val arquivos = pasta(ctx, pacote).listFiles().orEmpty()
        return arquivos.count { it.extension == "json" } to arquivos.count { it.extension == "png" }
    }
    fun hora(momento: Long): String =
        if (momento <= 0) "nunca" else SimpleDateFormat("HH:mm:ss", Locale("pt", "BR")).format(Date(momento))
    // Diagnóstico legível pra tela: o Fernando vê na hora onde travou.
    fun diagnostico(ctx: Context, pacoteProjeto: String): String {
        val alvo = alvo(ctx)
        val (telas, prints) = contar(ctx, pacoteProjeto.ifBlank { alvo })
        return buildString {
            append("Acessibilidade ligada: ").append(if (ativa(ctx)) "sim" else "NÃO — toque em Ligar captura").append('\n')
            append("Serviço rodando: ").append(if (servicoRodando) "sim" else "não").append('\n')
            append("Pacote alvo: ").append(alvo.ifBlank { "(nenhum — toque em Abrir o alvo)" }).append('\n')
            append("Último app visto: ").append(ultimoEventoPacote.ifBlank { "nenhum" })
                .append(" às ").append(hora(ultimoEventoMomento)).append('\n')
            append("Capturas guardadas: $telas tela(s), $prints print(s)").append('\n')
            append("Última captura: ").append(hora(ultimaCapturaMomento))
            if (ultimoErro.isNotBlank()) append('\n').append("Último erro: ").append(ultimoErro)
        }
    }
}

class ServicoCaptura : AccessibilityService() {
    private var ultimaAssinatura = ""
    private var ultimoHashPrint = ""
    private var ultimaTentativa = 0L
    private var capturando = false
    private val executor = Executors.newSingleThreadExecutor()
    private val handler = Handler(Looper.getMainLooper())
    private var botaoFlutuante: Button? = null
    private var janela: WindowManager? = null

    override fun onServiceConnected() {
        super.onServiceConnected()
        Captura.servicoRodando = true
        Captura.instancia = this
    }

    override fun onInterrupt() {}

    override fun onDestroy() {
        Captura.servicoRodando = false
        if (Captura.instancia === this) Captura.instancia = null
        esconderBotao()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(evento: AccessibilityEvent?) {
        evento ?: return
        val pacote = evento.packageName?.toString() ?: return
        if (pacote == packageName) { esconderBotao(); return }
        Captura.ultimoEventoPacote = pacote
        Captura.ultimoEventoMomento = System.currentTimeMillis()
        val alvo = Captura.alvo(this)
        if (alvo.isBlank() || pacote != alvo) { esconderBotao(); return }
        mostrarBotao()
        when (evento.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED ->
                handler.postDelayed({ capturar("troca de janela", forcar = false) }, 700)
            AccessibilityEvent.TYPE_VIEW_CLICKED ->
                handler.postDelayed({ capturar("toque", forcar = false) }, 900)
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED ->
                capturar("conteúdo mudou", forcar = false)
        }
    }

    // Captura a tela atual do alvo. forcar = botão flutuante (sem dedup).
    fun capturar(motivo: String, forcar: Boolean) {
        val alvo = Captura.alvo(this)
        if (alvo.isBlank()) return
        val agora = System.currentTimeMillis()
        if (capturando) return
        if (!forcar && agora - ultimaTentativa < 2500) return
        ultimaTentativa = agora

        val textos = mutableListOf<String>()
        var tituloJanela = ""
        runCatching {
            val raiz = rootInActiveWindow
            tituloJanela = raiz?.className?.toString()?.substringAfterLast('.') ?: ""
            coletar(raiz, textos, 0)
        }
        val limpos = textos.map { it.trim() }.filter { it.length in 2..80 }.distinct().take(60)
        // Flutter e afins: árvore vazia NÃO pode impedir o print.
        val assinatura = if (limpos.isNotEmpty()) limpos.take(12).joinToString("|")
            else "sem-textos:$tituloJanela"
        if (!forcar && limpos.isNotEmpty() && assinatura == ultimaAssinatura) return
        ultimaAssinatura = assinatura
        capturando = true

        val pasta = Captura.pasta(this, alvo)
        val carimbo = agora.toString()
        val arquivoJson = File(pasta, "tela-$carimbo.json")
        val arquivoPng = File(pasta, "tela-$carimbo.png")
        runCatching {
            arquivoJson.writeText(JSONObject()
                .put("momento", agora).put("pacote", alvo)
                .put("motivo", motivo).put("janela", tituloJanela)
                .put("textos", JSONArray(limpos)).toString())
        }.onFailure { Captura.ultimoErro = "guardar tela: ${it.message}" }

        if (Build.VERSION.SDK_INT < 30) {
            capturando = false
            Captura.ultimaCapturaMomento = agora
            Captura.ultimoErro = "print exige Android 11+; textos guardados"
            atualizarBotao()
            return
        }
        // Esconde o botão pra ele não sair no print.
        botaoFlutuante?.visibility = View.INVISIBLE
        handler.postDelayed({
            runCatching {
                takeScreenshot(Display.DEFAULT_DISPLAY, executor, object : TakeScreenshotCallback {
                    override fun onSuccess(resultado: ScreenshotResult) {
                        runCatching {
                            val bitmap = Bitmap.wrapHardwareBuffer(resultado.hardwareBuffer, resultado.colorSpace)
                            if (bitmap != null) {
                                val copia = bitmap.copy(Bitmap.Config.ARGB_8888, false)
                                val bytes = java.io.ByteArrayOutputStream().also {
                                    copia.compress(Bitmap.CompressFormat.PNG, 90, it)
                                }.toByteArray()
                                val hash = MessageDigest.getInstance("MD5")
                                    .digest(bytes).joinToString("") { "%02x".format(it) }
                                if (!forcar && hash == ultimoHashPrint) {
                                    // Tela igual à anterior: descarta duplicada.
                                    arquivoJson.delete()
                                } else {
                                    ultimoHashPrint = hash
                                    arquivoPng.writeBytes(bytes)
                                    Captura.ultimaCapturaMomento = System.currentTimeMillis()
                                    Captura.ultimoErro = ""
                                }
                                copia.recycle(); bitmap.recycle()
                            }
                            resultado.hardwareBuffer.close()
                        }.onFailure { Captura.ultimoErro = "salvar print: ${it.message}" }
                        terminar()
                    }
                    override fun onFailure(codigo: Int) {
                        Captura.ultimoErro = "print recusado pelo Android (código $codigo)"
                        terminar()
                    }
                })
            }.onFailure {
                Captura.ultimoErro = "print: ${it.message}"
                terminar()
            }
        }, 120)
    }

    private fun terminar() {
        capturando = false
        handler.post {
            botaoFlutuante?.visibility = View.VISIBLE
            atualizarBotao()
        }
    }

    // ---------- Botão flutuante por cima do alvo ----------
    private fun mostrarBotao() {
        if (botaoFlutuante != null) { atualizarBotao(); return }
        runCatching {
            val wm = getSystemService(WindowManager::class.java) ?: return
            janela = wm
            val densidade = resources.displayMetrics.density
            val botao = Button(this).apply {
                setTextColor(Color.WHITE)
                textSize = 13f
                background = GradientDrawable().apply {
                    cornerRadius = 28f * densidade
                    setColor(Color.rgb(0, 150, 110))
                }
                setPadding((16 * densidade).toInt(), (10 * densidade).toInt(),
                    (16 * densidade).toInt(), (10 * densidade).toInt())
                setOnClickListener {
                    capturar("botão flutuante", forcar = true)
                    Toast.makeText(this@ServicoCaptura, "Capturando esta tela...", Toast.LENGTH_SHORT).show()
                }
                setOnLongClickListener {
                    startActivity(Intent(this@ServicoCaptura, MainActivity::class.java)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                    true
                }
            }
            val params = WindowManager.LayoutParams(
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.BOTTOM or Gravity.END
                x = (16 * densidade).toInt()
                y = (110 * densidade).toInt()
            }
            wm.addView(botao, params)
            botaoFlutuante = botao
            atualizarBotao()
        }.onFailure { Captura.ultimoErro = "botão flutuante: ${it.message}" }
    }

    private fun atualizarBotao() {
        val botao = botaoFlutuante ?: return
        val (telas, _) = Captura.contar(this, Captura.alvo(this))
        handler.post { botao.text = "Capturar ($telas)" }
    }

    private fun esconderBotao() {
        val botao = botaoFlutuante ?: return
        runCatching { janela?.removeView(botao) }
        botaoFlutuante = null
    }

    private fun coletar(no: AccessibilityNodeInfo?, textos: MutableList<String>, nivel: Int) {
        if (no == null || nivel > 14 || textos.size > 120) return
        no.text?.toString()?.let { textos.add(it) }
        no.contentDescription?.toString()?.let { textos.add(it) }
        for (i in 0 until no.childCount) coletar(no.getChild(i), textos, nivel + 1)
    }
}

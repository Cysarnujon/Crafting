package com.cysarnujon.crafting

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView

object Tema {
    val fundo = Color.parseColor("#0E1116")
    val cartao = Color.parseColor("#171D26")
    val cartao2 = Color.parseColor("#1F2836")
    val texto = Color.parseColor("#F2F5F7")
    val suave = Color.parseColor("#9AA7B4")
    val verde = Color.parseColor("#2FBF9B")
    val amarelo = Color.parseColor("#FFC857")
    val vermelho = Color.parseColor("#FF6B6B")
    val linha = Color.parseColor("#2A3444")
}

fun Context.dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

fun fundoArredondado(cor: Int, raio: Float = 16f, borda: Int = 0): GradientDrawable =
    GradientDrawable().apply {
        setColor(cor); cornerRadius = raio
        if (borda != 0) setStroke(1, borda)
    }

fun Context.texto(t: String, tamanho: Float = 15f, cor: Int = Tema.texto, negrito: Boolean = false): TextView =
    TextView(this).apply {
        text = t; textSize = tamanho; setTextColor(cor)
        if (negrito) typeface = Typeface.DEFAULT_BOLD
        setLineSpacing(0f, 1.15f)
    }

fun Context.botao(t: String, principal: Boolean = false, aoTocar: () -> Unit): Button =
    Button(this).apply {
        text = t; isAllCaps = false; textSize = 14f
        setTextColor(if (principal) Color.parseColor("#06231C") else Tema.texto)
        background = fundoArredondado(if (principal) Tema.verde else Tema.cartao2, 28f, Tema.linha)
        minHeight = dp(44); minimumHeight = dp(44)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        setOnClickListener { aoTocar() }
    }

fun Context.campo(dica: String, valor: String = "", linhas: Int = 1): EditText =
    EditText(this).apply {
        hint = dica; setText(valor); setHintTextColor(Tema.suave); setTextColor(Tema.texto)
        textSize = 15f; background = fundoArredondado(Tema.cartao, 14f, Tema.linha)
        setPadding(dp(14), dp(12), dp(14), dp(12))
        if (linhas > 1) { minLines = linhas; gravity = Gravity.TOP }
    }

fun Context.cartao(): LinearLayout = LinearLayout(this).apply {
    orientation = LinearLayout.VERTICAL
    background = fundoArredondado(Tema.cartao, 18f, Tema.linha)
    setPadding(dp(16), dp(14), dp(16), dp(14))
}

fun LinearLayout.espaco(ctx: Context, altura: Int = 12) {
    addView(View(ctx), LinearLayout.LayoutParams(-1, ctx.dp(altura)))
}

fun LinearLayout.linhaBotoes(ctx: Context, vararg botoes: Button) {
    val linha = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL }
    botoes.forEachIndexed { i, b ->
        val lp = LinearLayout.LayoutParams(0, -2, 1f)
        if (i > 0) lp.leftMargin = ctx.dp(8)
        linha.addView(b, lp)
    }
    addView(linha, LinearLayout.LayoutParams(-1, -2))
}

fun tamanhoLegivel(bytes: Long): String = when {
    bytes >= 1_000_000_000 -> String.format("%.2f GB", bytes / 1e9)
    bytes >= 1_000_000 -> String.format("%.1f MB", bytes / 1e6)
    bytes >= 1_000 -> String.format("%.1f KB", bytes / 1e3)
    else -> "$bytes B"
}

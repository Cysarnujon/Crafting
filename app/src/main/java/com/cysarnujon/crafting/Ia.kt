package com.cysarnujon.crafting

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** IA opcional: Gemini OU NVIDIA, uma ativa por vez. Chave criptografada so no aparelho. */
object Ia {
    private const val PREFS = "crafting_ia"
    private const val ALIAS = "crafting_chave_ia"

    fun provedor(ctx: Context): String =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("provedor", "Gemini") ?: "Gemini"

    fun definirProvedor(ctx: Context, provedor: String) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString("provedor", provedor).apply()
    }

    fun temChave(ctx: Context, provedor: String): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains("chave_$provedor")

    fun salvarChave(ctx: Context, provedor: String, chave: String) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (chave.isBlank()) { prefs.edit().remove("chave_$provedor").apply(); return }
        prefs.edit().putString("chave_$provedor", criptografar(chave.trim())).apply()
    }

    // Segredo generico (ex.: token do GitHub), mesmo cofre criptografado no aparelho.
    fun salvarSegredo(ctx: Context, nome: String, valor: String) {
        val prefs = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (valor.isBlank()) prefs.edit().remove("segredo_$nome").apply()
        else prefs.edit().putString("segredo_$nome", criptografar(valor.trim())).apply()
    }
    fun temSegredo(ctx: Context, nome: String): Boolean =
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).contains("segredo_$nome")
    fun lerSegredo(ctx: Context, nome: String): String? {
        val guardado = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("segredo_$nome", null) ?: return null
        return runCatching { descriptografar(guardado) }.getOrNull()
    }

    private fun chave(ctx: Context, provedor: String): String? {
        val guardada = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString("chave_$provedor", null) ?: return null
        return runCatching { descriptografar(guardada) }.getOrNull()
    }

    private fun chaveMestra(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getEntry(ALIAS, null) as? KeyStore.SecretKeyEntry)?.let { return it.secretKey }
        val gerador = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        gerador.init(
            KeyGenParameterSpec.Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build()
        )
        return gerador.generateKey()
    }

    private fun criptografar(texto: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, chaveMestra())
        val dados = cipher.doFinal(texto.toByteArray(Charsets.UTF_8))
        return Base64.encodeToString(cipher.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(dados, Base64.NO_WRAP)
    }

    private fun descriptografar(guardado: String): String {
        val partes = guardado.split(":")
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, chaveMestra(), GCMParameterSpec(128, Base64.decode(partes[0], Base64.NO_WRAP)))
        return String(cipher.doFinal(Base64.decode(partes[1], Base64.NO_WRAP)), Charsets.UTF_8)
    }

    /** Chamada em segundo plano. Devolve texto ou lanca excecao com motivo legivel. */
    fun perguntar(ctx: Context, instrucao: String): String {
        val provedor = provedor(ctx)
        val chave = chave(ctx, provedor) ?: throw IllegalStateException("Sem chave do $provedor. Cole a chave ou use o modo local.")
        return if (provedor == "NVIDIA") perguntarNvidia(chave, instrucao) else perguntarGemini(chave, instrucao)
    }

    private fun post(url: String, corpo: String, cabecalhos: Map<String, String>): String {
        val conexao = URL(url).openConnection() as HttpURLConnection
        conexao.requestMethod = "POST"
        conexao.connectTimeout = 30000; conexao.readTimeout = 120000
        conexao.doOutput = true
        conexao.setRequestProperty("Content-Type", "application/json")
        cabecalhos.forEach { (k, v) -> conexao.setRequestProperty(k, v) }
        conexao.outputStream.use { it.write(corpo.toByteArray(Charsets.UTF_8)) }
        val codigo = conexao.responseCode
        val fluxo = if (codigo in 200..299) conexao.inputStream else conexao.errorStream
        val resposta = fluxo?.bufferedReader()?.readText().orEmpty()
        if (codigo !in 200..299) throw IllegalStateException("A IA respondeu $codigo: ${resposta.take(300)}")
        return resposta
    }

    private fun perguntarGemini(chave: String, instrucao: String): String {
        val corpo = JSONObject().put(
            "contents", JSONArray().put(
                JSONObject().put("parts", JSONArray().put(JSONObject().put("text", instrucao)))
            )
        ).toString()
        val resposta = post(
            "https://generativelanguage.googleapis.com/v1beta/models/gemini-2.0-flash:generateContent",
            corpo, mapOf("x-goog-api-key" to chave)
        )
        val candidatos = JSONObject(resposta).optJSONArray("candidates")
        val partes = candidatos?.optJSONObject(0)?.optJSONObject("content")?.optJSONArray("parts")
        val texto = StringBuilder()
        if (partes != null) for (i in 0 until partes.length()) texto.append(partes.optJSONObject(i)?.optString("text").orEmpty())
        if (texto.isBlank()) throw IllegalStateException("A IA nao devolveu texto.")
        return texto.toString()
    }

    private fun perguntarNvidia(chave: String, instrucao: String): String {
        val corpo = JSONObject()
            .put("model", "meta/llama-3.3-70b-instruct")
            .put("messages", JSONArray().put(JSONObject().put("role", "user").put("content", instrucao)))
            .put("temperature", 0.4)
            .toString()
        val resposta = post(
            "https://integrate.api.nvidia.com/v1/chat/completions",
            corpo, mapOf("Authorization" to "Bearer $chave")
        )
        val texto = JSONObject(resposta).optJSONArray("choices")?.optJSONObject(0)
            ?.optJSONObject("message")?.optString("content").orEmpty()
        if (texto.isBlank()) throw IllegalStateException("A IA nao devolveu texto.")
        return texto
    }

    fun instrucaoAnalise(p: Projeto): String = """
        Voce ajuda numa reconstrucao clean-room de aplicativo Android.
        Regra: nada de codigo, logo, nome, texto ou conteudo do original. So comportamento, telas, funcoes e dados observados.
        Responda em portugues, direto, em topicos curtos:
        1. O que este aplicativo faz, pelo estudo abaixo.
        2. Telas provaveis que ainda faltam mapear.
        3. Funcoes provaveis que ainda faltam mapear.
        4. Dados que ele provavelmente guarda.
        5. Riscos e limites da reconstrucao.
        6. Ordem sugerida de construcao em modulos separados.

        ESTUDO E MAPA ATUAL:
        ${Plano.gerar(p).take(12000)}
    """.trimIndent()
}

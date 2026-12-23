package com.cysarnujon.crafting

import android.content.ContentProvider
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

// Atualizar o Crafting por dentro do app, como no Baixar e na DroidStore:
// olha a ultima release no GitHub, baixa o APK e abre a instalacao por cima.
object Atualizacao {
    private const val REPO = "Cysarnujon/Crafting"

    data class VersaoNova(val versao: String, val urlApk: String, val tamanho: Long, val notas: String)

    fun versaoAtual(ctx: Context): String = runCatching {
        @Suppress("DEPRECATION") ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "?"
    }.getOrDefault("?")

    private fun comparar(a: String, b: String): Int {
        val pa = a.removePrefix("v").split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        val pb = b.removePrefix("v").split(".").map { it.filter { c -> c.isDigit() }.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val d = (pa.getOrNull(i) ?: 0) - (pb.getOrNull(i) ?: 0)
            if (d != 0) return d
        }
        return 0
    }

    fun verificar(ctx: Context): VersaoNova? {
        val conexao = URL("https://api.github.com/repos/$REPO/releases/latest")
            .openConnection() as HttpURLConnection
        conexao.connectTimeout = 15000; conexao.readTimeout = 15000
        conexao.setRequestProperty("Accept", "application/vnd.github+json")
        conexao.setRequestProperty("User-Agent", "Crafting")
        if (conexao.responseCode != 200) return null
        val json = JSONObject(conexao.inputStream.bufferedReader().readText())
        val tag = json.optString("tag_name", "")
        if (tag.isBlank() || comparar(tag, versaoAtual(ctx)) <= 0) return null
        val assets = json.optJSONArray("assets") ?: return null
        for (i in 0 until assets.length()) {
            val asset = assets.getJSONObject(i)
            if (asset.optString("name").endsWith(".apk", true)) {
                return VersaoNova(
                    tag.removePrefix("v"),
                    asset.optString("browser_download_url"),
                    asset.optLong("size", 0),
                    json.optString("body", "")
                )
            }
        }
        return null
    }

    // Baixa com progresso (0..100, -1 se nao souber o tamanho) e devolve o arquivo.
    fun baixar(ctx: Context, nova: VersaoNova, progresso: (Int) -> Unit): File {
        val destino = File(ctx.cacheDir, "crafting-${nova.versao}.apk")
        val conexao = URL(nova.urlApk).openConnection() as HttpURLConnection
        conexao.connectTimeout = 20000; conexao.readTimeout = 60000
        conexao.setRequestProperty("User-Agent", "Crafting")
        conexao.instanceFollowRedirects = true
        val total = if (nova.tamanho > 0) nova.tamanho else conexao.contentLengthLong
        conexao.inputStream.use { entrada ->
            destino.outputStream().use { saida ->
                val buffer = ByteArray(64 * 1024)
                var lidos = 0L; var ultimo = -1
                while (true) {
                    val n = entrada.read(buffer); if (n < 0) break
                    saida.write(buffer, 0, n); lidos += n
                    val pct = if (total > 0) (lidos * 100 / total).toInt() else -1
                    if (pct != ultimo) { ultimo = pct; progresso(pct) }
                }
            }
        }
        return destino
    }

    fun instalar(ctx: Context, arquivo: File) {
        val uri = Uri.parse("content://${ctx.packageName}.arquivos/${arquivo.name}")
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        ctx.startActivity(intent)
    }

    // Verificacao silenciosa uma vez por dia.
    fun deveVerificarHoje(ctx: Context): Boolean {
        val prefs = ctx.getSharedPreferences("atualizacao", Context.MODE_PRIVATE)
        val hoje = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        if (prefs.getString("ultima", "") == hoje) return false
        prefs.edit().putString("ultima", hoje).apply()
        return true
    }
}

// Serve o APK baixado para o instalador do Android, sem biblioteca externa.
class ProvedorArquivo : ContentProvider() {
    override fun onCreate(): Boolean = true
    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? {
        val ctx = context ?: return null
        val nome = uri.lastPathSegment?.replace(Regex("[^A-Za-z0-9._-]"), "_") ?: return null
        val arquivo = File(ctx.cacheDir, nome)
        if (!arquivo.exists()) return null
        return ParcelFileDescriptor.open(arquivo, ParcelFileDescriptor.MODE_READ_ONLY)
    }
    override fun getType(uri: Uri): String =
        if (uri.lastPathSegment?.endsWith(".zip") == true) "application/zip"
        else "application/vnd.android.package-archive"
    override fun query(uri: Uri, p: Array<out String>?, s: String?, a: Array<out String>?, o: String?): Cursor? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, s: String?, a: Array<out String>?): Int = 0
    override fun update(uri: Uri, v: ContentValues?, s: String?, a: Array<out String>?): Int = 0
}

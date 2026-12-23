package com.cysarnujon.crafting

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File
import java.util.zip.ZipFile

data class AppInstalado(val nome: String, val pacote: String, val versao: String)

object Estudo {
    @Suppress("DEPRECATION")
    private fun flags(): Int = PackageManager.GET_PERMISSIONS or PackageManager.GET_ACTIVITIES or
        PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS or PackageManager.GET_PROVIDERS or
        PackageManager.GET_META_DATA

    fun appsInstalados(ctx: Context): List<AppInstalado> {
        val pm = ctx.packageManager
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        @Suppress("DEPRECATION")
        val resolvidos = pm.queryIntentActivities(intent, 0)
        val vistos = mutableSetOf<String>()
        val lista = mutableListOf<AppInstalado>()
        for (r in resolvidos) {
            val pacote = r.activityInfo.packageName
            if (pacote == ctx.packageName || !vistos.add(pacote)) continue
            val nome = runCatching { pm.getApplicationLabel(r.activityInfo.applicationInfo).toString() }.getOrDefault(pacote)
            val versao = runCatching {
                @Suppress("DEPRECATION") pm.getPackageInfo(pacote, 0).versionName ?: ""
            }.getOrDefault("")
            lista.add(AppInstalado(nome, pacote, versao))
        }
        return lista.sortedBy { it.nome.lowercase() }
    }

    fun estudarInstalado(ctx: Context, pacote: String): Projeto {
        val pm = ctx.packageManager
        @Suppress("DEPRECATION")
        val info = pm.getPackageInfo(pacote, flags())
        val nome = runCatching { pm.getApplicationLabel(info.applicationInfo!!).toString() }.getOrDefault(pacote)
        val p = Projeto(Repositorio.novoId(), nome)
        p.origem = "Aplicativo instalado"
        preencher(p, info, pm)
        info.applicationInfo?.sourceDir?.let { caminho ->
            p.estudo += "\n\nArquivo base: ${tamanhoLegivel(File(caminho).length())}"
            p.estudo += analisarZip(File(caminho))
        }
        info.applicationInfo?.splitSourceDirs?.let { splits ->
            if (splits.isNotEmpty()) p.estudo += "\nPartes divididas (splits): ${splits.size}"
        }
        return p
    }

    fun estudarArquivo(ctx: Context, arquivo: File, nomeOriginal: String): Projeto {
        val pm = ctx.packageManager
        val ehApks = nomeOriginal.lowercase().endsWith(".apks") || nomeOriginal.lowercase().endsWith(".xapk") ||
            nomeOriginal.lowercase().endsWith(".apkm")
        var base = arquivo
        var resumoPacote = ""
        if (ehApks) {
            ZipFile(arquivo).use { zip ->
                val entradas = zip.entries().toList()
                resumoPacote = "\n\nPacote dividido: ${entradas.size} arquivos dentro"
                entradas.forEach { e -> resumoPacote += "\n- ${e.name} (${tamanhoLegivel(e.size)})" }
                val baseEntrada = entradas.firstOrNull { it.name == "base.apk" }
                    ?: entradas.filter { it.name.endsWith(".apk") }.maxByOrNull { it.size }
                    ?: throw IllegalArgumentException("Nenhum APK dentro do pacote")
                val destino = File(ctx.cacheDir, "base-estudo.apk")
                zip.getInputStream(baseEntrada).use { entrada -> destino.outputStream().use { entrada.copyTo(it) } }
                base = destino
            }
        }
        @Suppress("DEPRECATION")
        val info = pm.getPackageArchiveInfo(base.absolutePath, flags())
            ?: throw IllegalArgumentException("Nao consegui ler esse APK")
        info.applicationInfo?.sourceDir = base.absolutePath
        info.applicationInfo?.publicSourceDir = base.absolutePath
        val nome = runCatching {
            info.applicationInfo?.let { pm.getApplicationLabel(it).toString() }
        }.getOrNull()?.takeIf { it.isNotBlank() && !it.startsWith("net.") && !it.startsWith("com.") }
            ?: nomeOriginal.substringBeforeLast('.')
        val p = Projeto(Repositorio.novoId(), nome)
        p.origem = if (ehApks) "Arquivo APKS" else "Arquivo APK"
        preencher(p, info, pm)
        p.estudo += "\n\nArquivo: $nomeOriginal (${tamanhoLegivel(arquivo.length())})"
        p.estudo += resumoPacote
        p.estudo += analisarZip(base)
        return p
    }

    private fun preencher(p: Projeto, info: PackageInfo, pm: PackageManager) {
        p.pacote = info.packageName ?: ""
        val codigo = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else @Suppress("DEPRECATION") info.versionCode.toLong()
        p.versao = "${info.versionName ?: "?"} ($codigo)"
        val app: ApplicationInfo? = info.applicationInfo
        val sb = StringBuilder()
        sb.append("Pacote: ${p.pacote}\nVersao: ${p.versao}")
        app?.let {
            sb.append("\nAndroid minimo (minSdk): ${it.minSdkVersion}")
            sb.append("\nAndroid alvo (targetSdk): ${it.targetSdkVersion}")
            sb.append("\nBackup permitido: ${if (it.flags and ApplicationInfo.FLAG_ALLOW_BACKUP != 0) "sim" else "nao"}")
            sb.append("\nDepuravel: ${if (it.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0) "sim" else "nao"}")
            it.nativeLibraryDir?.let { dir -> sb.append("\nBibliotecas nativas em: $dir") }
        }
        val permissoes = info.requestedPermissions?.toList().orEmpty()
        sb.append("\n\nPermissoes (${permissoes.size}):")
        if (permissoes.isEmpty()) sb.append("\n- nenhuma")
        permissoes.sorted().forEach { sb.append("\n- ${it.removePrefix("android.permission.")}") }
        fun componentes(titulo: String, nomes: List<String>) {
            sb.append("\n\n$titulo (${nomes.size}):")
            if (nomes.isEmpty()) sb.append("\n- nenhum")
            nomes.sorted().take(80).forEach { sb.append("\n- ${it.substringAfterLast('.')}") }
            if (nomes.size > 80) sb.append("\n- ... e mais ${nomes.size - 80}")
        }
        componentes("Telas declaradas (activities)", info.activities?.map { it.name }.orEmpty())
        componentes("Servicos", info.services?.map { it.name }.orEmpty())
        componentes("Recebedores", info.receivers?.map { it.name }.orEmpty())
        componentes("Provedores", info.providers?.map { it.name }.orEmpty())
        val meta = app?.metaData
        if (meta != null && !meta.isEmpty) {
            sb.append("\n\nDados do manifesto (${meta.size()}):")
            meta.keySet().sorted().take(40).forEach { sb.append("\n- $it") }
        }
        sb.append("\n\nLeitura clean-room: isto e so estrutura publica do pacote. Nenhum codigo, imagem ou texto do original foi copiado.")
        p.estudo = sb.toString()
    }

    fun analisarZip(apk: File): String {
        if (!apk.exists()) return ""
        return runCatching {
            ZipFile(apk).use { zip ->
                val entradas = zip.entries().toList()
                val dex = entradas.filter { it.name.matches(Regex("classes\\d*\\.dex")) }
                val nativas = entradas.filter { it.name.startsWith("lib/") && it.name.endsWith(".so") }
                val arquiteturas = nativas.mapNotNull { it.name.split("/").getOrNull(1) }.distinct()
                val recursos = entradas.count { it.name.startsWith("res/") }
                val assets = entradas.filter { it.name.startsWith("assets/") && !it.isDirectory }
                val tecnologia = when {
                    entradas.any { it.name.contains("libflutter.so") } -> "Flutter"
                    entradas.any { it.name.contains("libreactnative") || it.name.contains("index.android.bundle") } -> "React Native"
                    entradas.any { it.name.startsWith("lib/") && it.name.contains("libunity") } -> "Unity"
                    entradas.any { it.name.contains("libmonodroid") } -> "Xamarin/.NET"
                    else -> "Nativo Android (provavel)"
                }
                val sb = StringBuilder()
                sb.append("\n\nEstrutura interna:")
                sb.append("\n- Tecnologia provavel: $tecnologia")
                sb.append("\n- Arquivos no pacote: ${entradas.size}")
                sb.append("\n- Codigo compilado (dex): ${dex.size} arquivo(s), ${tamanhoLegivel(dex.sumOf { it.size })}")
                sb.append("\n- Recursos (res): $recursos")
                sb.append("\n- Assets: ${assets.size} arquivo(s), ${tamanhoLegivel(assets.sumOf { it.size })}")
                sb.append("\n- Bibliotecas nativas: ${nativas.size}")
                if (arquiteturas.isNotEmpty()) sb.append("\n- Arquiteturas: ${arquiteturas.joinToString(", ")}")
                nativas.sortedByDescending { it.size }.take(15).forEach {
                    sb.append("\n  - ${it.name.substringAfterLast('/')} (${tamanhoLegivel(it.size)})")
                }
                val pastasAssets = assets.mapNotNull { it.name.removePrefix("assets/").substringBefore('/').takeIf { s -> s.isNotBlank() } }
                    .distinct().sorted()
                if (pastasAssets.isNotEmpty()) sb.append("\n- Pastas em assets: ${pastasAssets.take(30).joinToString(", ")}")
                sb.toString()
            }
        }.getOrDefault("\n\nEstrutura interna: nao consegui abrir o pacote.")
    }
}

package com.cysarnujon.crafting

import android.content.Context
import android.util.Base64
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.Normalizer
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Etapa Construir: do mapa/plano nasce um projeto Android novo, modulo por modulo.
 * Sem IA: esqueleto compilavel + pacote exportavel. Com IA (Gemini/NVIDIA):
 * cada modulo e escrito pela IA seguindo um contrato fixo, para compilar junto.
 * Com token do GitHub (so no aparelho): envia, dispara o build, le o erro e
 * corrige em loop (maximo 3 voltas por vez, tudo registrado no estudo).
 */
object Construcao {

    data class Modulo(val nome: String, val arquivo: String, val objeto: String, val descricao: String, val tela: Boolean = false)

    fun slug(texto: String): String {
        val semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        return semAcento.lowercase().replace(Regex("[^a-z0-9]+"), "").ifBlank { "clone" }
    }

    fun nomeClone(p: Projeto): String = p.nomeClone.ifBlank { p.nome + " Clone" }
    fun pacoteClone(p: Projeto): String = "com.cysarnujon." + slug(nomeClone(p))

    private fun nomeObjeto(texto: String): String {
        val semAcento = Normalizer.normalize(texto, Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "")
        val partes = semAcento.split(Regex("[^A-Za-z0-9]+")).filter { it.isNotBlank() }
        val nome = partes.joinToString("") { it.replaceFirstChar { ch -> ch.uppercase() } }
        return if (nome.isBlank() || nome.first().isDigit()) "Tela$nome" else nome
    }

    fun modulos(p: Projeto): List<Modulo> {
        val base = "app/src/main/java/" + pacoteClone(p).replace('.', '/')
        val lista = mutableListOf(
            Modulo("Dados", "$base/Dados.kt", "Dados",
                "Guardar e ler os dados locais do aplicativo: " +
                    p.mapa.filter { it.tipo == "Dado" }.joinToString("; ") { it.nome + " (" + it.detalhe + ")" }
                        .ifBlank { "registros do usuário" } + ". Usar SharedPreferences/arquivos, sem biblioteca externa.")
        )
        val telas = p.mapa.filter { it.tipo == "Tela" }.take(10)
        if (telas.isEmpty()) {
            lista.add(Modulo("Tela inicial", "$base/TelaInicial.kt", "TelaInicial",
                "Tela inicial do aplicativo, com as funções principais do mapa.", tela = true))
        } else telas.forEach { tela ->
            val objeto = "Tela" + nomeObjeto(tela.nome)
            lista.add(Modulo("Tela " + tela.nome, "$base/$objeto.kt", objeto,
                "Tela \"" + tela.nome + "\": " + tela.detalhe.ifBlank { "reconstruir a partir do mapa e dos prints" }, tela = true))
        }
        lista.add(Modulo("Funções", "$base/Funcoes.kt", "Funções",
            "Funções do aplicativo: " + p.mapa.filter { it.tipo == "Função" }
                .joinToString("; ") { it.nome + " (" + it.detalhe + ")" }.ifBlank { "funções principais" }))
        lista.add(Modulo("Ajustes", "$base/Ajustes.kt", "Ajustes",
            "Tela de ajustes: tema, permissões, backup/exportação e sobre.", tela = true))
        return lista
    }

    fun registrar(p: Projeto, linha: String) {
        val hora = java.text.SimpleDateFormat("HH:mm", java.util.Locale.US).format(java.util.Date())
        p.registroConstrucao = (p.registroConstrucao + "\n[$hora] " + linha).trim().takeLast(6000)
    }

    fun escrever(raiz: File, caminho: String, conteudo: String) {
        val arquivo = File(raiz, caminho)
        arquivo.parentFile?.mkdirs()
        arquivo.writeText(conteudo)
    }

    /** Esqueleto Android compilavel, sem IA. Nao apaga modulo ja gerado pela IA. */
    fun gerarEsqueleto(ctx: Context, p: Projeto): List<String> {
        val raiz = Repositorio.pastaCodigo(ctx, p)
        val nome = nomeClone(p); val pacote = pacoteClone(p)
        val caminhoPacote = pacote.replace('.', '/')
        escrever(raiz, "settings.gradle.kts",
            "pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\n" +
            "dependencyResolutionManagement { repositories { google(); mavenCentral() } }\n" +
            "rootProject.name = \"${slug(nome)}\"\ninclude(\":app\")\n")
        escrever(raiz, "build.gradle.kts",
            "plugins {\n    id(\"com.android.application\") version \"8.5.2\" apply false\n" +
            "    id(\"org.jetbrains.kotlin.android\") version \"2.0.20\" apply false\n}\n")
        escrever(raiz, "app/build.gradle.kts", """
            plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
            android {
                namespace = "$pacote"
                compileSdk = 35
                defaultConfig {
                    applicationId = "$pacote"
                    minSdk = 24
                    targetSdk = 34
                    versionCode = 1
                    versionName = "1.0"
                }
                buildTypes { release { isMinifyEnabled = false } }
                compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
                kotlinOptions { jvmTarget = "17" }
            }
        """.trimIndent() + "\n")
        escrever(raiz, "app/src/main/AndroidManifest.xml", """
            <?xml version="1.0" encoding="utf-8"?>
            <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                <uses-permission android:name="android.permission.INTERNET" />
                <application android:label="$nome" android:theme="@android:style/Theme.Material.NoActionBar"
                    android:allowBackup="true">
                    <activity android:name=".MainActivity" android:exported="true">
                        <intent-filter>
                            <action android:name="android.intent.action.MAIN" />
                            <category android:name="android.intent.category.LAUNCHER" />
                        </intent-filter>
                    </activity>
                </application>
            </manifest>
        """.trimIndent() + "\n")
        escrever(raiz, ".github/workflows/build.yml", workflow(nome))
        escrever(raiz, "README.md",
            "# $nome\n\nReconstrucao clean-room feita pelo Crafting a partir do estudo de ${p.nome}.\n" +
            "Nome, visual e textos próprios. Nada de código ou conteúdo do original.\n\n" +
            Plano.gerar(p) + "\n")
        // Modulos: cria o molde so se ainda nao existe (nao apaga codigo da IA).
        modulos(p).forEach { modulo ->
            val arquivo = File(raiz, modulo.arquivo)
            if (!arquivo.exists()) escrever(raiz, modulo.arquivo, moldeModulo(pacote, modulo))
        }
        escrever(raiz, "app/src/main/java/$caminhoPacote/MainActivity.kt", mainActivity(p))
        val arquivos = raiz.walkTopDown().filter { it.isFile }
            .map { it.relativeTo(raiz).path.replace('\\', '/') }.sorted().toList()
        p.arquivosGerados = arquivos.toMutableList()
        registrar(p, "Esqueleto gerado: ${arquivos.size} arquivos, pacote $pacote.")
        Repositorio.salvar(ctx, p)
        return arquivos
    }

    private fun workflow(nome: String): String = """
        name: Build APK
        on:
          workflow_dispatch:
          push:
            branches: [ main ]
        permissions:
          contents: write
        jobs:
          build:
            runs-on: ubuntu-latest
            steps:
              - uses: actions/checkout@v4
              - uses: actions/setup-java@v4
                with: { distribution: 'temurin', java-version: '17' }
              - uses: gradle/actions/setup-gradle@v6
                with: { gradle-version: '8.11.1' }
              - run: gradle assembleDebug
              - uses: actions/upload-artifact@v4
                with:
                  name: ${slug(nome)}-apk
                  path: app/build/outputs/apk/debug/app-debug.apk
    """.trimIndent() + "\n"

    private fun moldeModulo(pacote: String, modulo: Modulo): String =
        if (modulo.tela) """
            package $pacote

            import android.content.Context
            import android.view.View
            import android.widget.LinearLayout
            import android.widget.TextView

            // ${modulo.descricao}
            object ${modulo.objeto} {
                fun criarTela(ctx: Context): View {
                    val coluna = LinearLayout(ctx).apply { orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48) }
                    coluna.addView(TextView(ctx).apply { text = "${modulo.nome}"; textSize = 24f })
                    coluna.addView(TextView(ctx).apply { text = "Modulo gerado pelo Crafting. Gere com IA para preencher as funcoes do mapa." })
                    return coluna
                }
            }
        """.trimIndent() + "\n"
        else """
            package $pacote

            import android.content.Context

            // ${modulo.descricao}
            object ${modulo.objeto} {
                fun iniciar(ctx: Context) { /* preenchido pela IA ou a mao */ }
            }
        """.trimIndent() + "\n"

    private fun mainActivity(p: Projeto): String {
        val pacote = pacoteClone(p)
        val telas = modulos(p).filter { it.tela }
        val botoes = telas.joinToString("\n") { modulo ->
            "        coluna.addView(Button(this).apply { text = \"${modulo.nome}\"; " +
                "setOnClickListener { setContentView(${modulo.objeto}.criarTela(this@MainActivity)) } })"
        }
        return """
            package $pacote

            import android.app.Activity
            import android.os.Bundle
            import android.widget.Button
            import android.widget.LinearLayout
            import android.widget.ScrollView
            import android.widget.TextView

            class MainActivity : Activity() {
                override fun onCreate(savedInstanceState: Bundle?) {
                    super.onCreate(savedInstanceState)
                    Dados.iniciar(this)
                    val coluna = LinearLayout(this).apply {
                        orientation = LinearLayout.VERTICAL; setPadding(48, 48, 48, 48)
                    }
                    coluna.addView(TextView(this).apply { text = "${nomeClone(p)}"; textSize = 28f })
            $botoes
                    setContentView(ScrollView(this).apply { addView(coluna) })
                }
            }
        """.trimIndent() + "\n"
    }

    /** IA escreve cada modulo, um por vez, seguindo o contrato. Chamada em segundo plano. */
    fun gerarComIa(ctx: Context, p: Projeto, progresso: (String) -> Unit) {
        gerarEsqueleto(ctx, p)
        val raiz = Repositorio.pastaCodigo(ctx, p)
        val pacote = pacoteClone(p)
        val lista = modulos(p)
        lista.forEachIndexed { indice, modulo ->
            progresso("Gerando ${modulo.nome} (${indice + 1}/${lista.size})...")
            val contrato = if (modulo.tela)
                "object ${modulo.objeto} com fun criarTela(ctx: Context): View, tela completa e funcional em Android Views (sem Compose, sem biblioteca externa)"
            else "object ${modulo.objeto} com fun iniciar(ctx: Context) e as funções públicas que as telas usam"
            val instrucao = """
                Escreva UM arquivo Kotlin completo para um aplicativo Android novo (clean-room).
                Responda SO com o código Kotlin, sem explicacao e sem cerca de código.
                Regras obrigatorias:
                - package $pacote
                - $contrato
                - So Android SDK e Kotlin padrao. Nada de AndroidX, Compose ou biblioteca externa.
                - Nome, textos e visual próprios. Nada do aplicativo original.
                - Código que compila: imports certos, sem referencia a arquivo que não existe.
                - Pode usar Dados.iniciar(ctx) e Funções se precisar; não invente outros objetos.
                Módulo: ${modulo.nome}
                O que ele faz: ${modulo.descricao}
                Aplicativo: ${nomeClone(p)}, reconstrução funcional de um alvo estudado por fora.
                Mapa completo (telas, funções, dados):
                ${Plano.gerar(p).take(7000)}
            """.trimIndent()
            val resposta = Ia.perguntar(ctx, instrucao)
            val codigo = limparCodigo(resposta)
            if (!codigo.contains("package $pacote") || !codigo.contains("object ${modulo.objeto}")) {
                registrar(p, "IA devolveu ${modulo.nome} fora do contrato; mantido o molde.")
                progresso("${modulo.nome}: fora do contrato, mantido o molde")
            } else {
                escrever(raiz, modulo.arquivo, codigo.trim() + "\n")
                registrar(p, "Módulo ${modulo.nome} gerado pela IA (${codigo.length} caracteres).")
                progresso("${modulo.nome} pronto")
            }
            Repositorio.salvar(ctx, p)
        }
        gerarEsqueleto(ctx, p) // atualiza MainActivity e lista de arquivos sem apagar modulos
        progresso("Código gerado: ${p.arquivosGerados.size} arquivos")
    }

    private fun limparCodigo(resposta: String): String {
        var texto = resposta.trim()
        texto = texto.replace(Regex("^```[a-zA-Z]*\\s*"), "").replace(Regex("\\s*```$"), "")
        val inicio = texto.indexOf("package ")
        if (inicio > 0) texto = texto.substring(inicio)
        return texto.trim()
    }

    fun exportarPacote(ctx: Context, p: Projeto): File = Pacote.exportar(ctx, p)

    // ---------- GitHub (token so no aparelho) ----------

    private fun github(token: String, metodo: String, caminho: String, corpo: JSONObject? = null): Pair<Int, String> {
        val conexao = URL("https://api.github.com$caminho").openConnection() as HttpURLConnection
        conexao.requestMethod = metodo
        conexao.connectTimeout = 20000; conexao.readTimeout = 60000
        conexao.setRequestProperty("Accept", "application/vnd.github+json")
        conexao.setRequestProperty("Authorization", "Bearer $token")
        conexao.setRequestProperty("User-Agent", "Crafting")
        if (corpo != null) {
            conexao.doOutput = true
            conexao.setRequestProperty("Content-Type", "application/json")
            conexao.outputStream.use { it.write(corpo.toString().toByteArray(Charsets.UTF_8)) }
        }
        val codigo = conexao.responseCode
        val fluxo = if (codigo in 200..299) conexao.inputStream else conexao.errorStream
        return codigo to (fluxo?.bufferedReader()?.readText().orEmpty())
    }

    /** Envia todos os arquivos gerados para dono/repo (cria o repo se nao existir). */
    fun enviarGithub(ctx: Context, p: Projeto, progresso: (String) -> Unit) {
        val token = Ia.lerSegredo(ctx, "github")
            ?: throw IllegalStateException("Cole o token do GitHub primeiro (fica só neste aparelho).")
        val repo = p.repoGithub.trim().removePrefix("https://github.com/").trim('/')
        if (!repo.contains('/')) throw IllegalStateException("Escreva o repositorio como dono/nome.")
        if (p.arquivosGerados.isEmpty()) gerarEsqueleto(ctx, p)
        val (codigoRepo, _) = github(token, "GET", "/repos/$repo")
        if (codigoRepo == 404) {
            progresso("Criando repositorio $repo...")
            val nome = repo.substringAfter('/')
            val (codigo, resposta) = github(token, "POST", "/user/repos",
                JSONObject().put("name", nome).put("private", false).put("auto_init", true))
            if (codigo !in 200..299) throw IllegalStateException("Não consegui criar o repo ($codigo): ${resposta.take(200)}")
            Thread.sleep(2000)
        } else if (codigoRepo !in 200..299) {
            throw IllegalStateException("GitHub respondeu $codigoRepo ao abrir $repo. Confira o token e o nome.")
        }
        val raiz = Repositorio.pastaCodigo(ctx, p)
        val arquivos = raiz.walkTopDown().filter { it.isFile }
            .map { it.relativeTo(raiz).path.replace('\\', '/') }.sorted().toList()
        arquivos.forEachIndexed { indice, caminho ->
            progresso("Enviando ${indice + 1}/${arquivos.size}: $caminho")
            val conteudo = File(raiz, caminho).readBytes()
            val (codigoGet, respostaGet) = github(token, "GET", "/repos/$repo/contents/$caminho")
            val corpo = JSONObject()
                .put("message", "Crafting: $caminho")
                .put("content", Base64.encodeToString(conteudo, Base64.NO_WRAP))
                .put("branch", "main")
            if (codigoGet == 200) {
                val sha = JSONObject(respostaGet).optString("sha")
                if (sha.isNotBlank()) corpo.put("sha", sha)
            }
            val (codigo, resposta) = github(token, "PUT", "/repos/$repo/contents/$caminho", corpo)
            if (codigo !in 200..299) {
                val dica = if (caminho.contains(".github/workflows"))
                    " O token precisa da permissão Workflows para esse arquivo." else ""
                throw IllegalStateException("Falhou em $caminho ($codigo): ${resposta.take(200)}$dica")
            }
        }
        registrar(p, "Código enviado para $repo (${arquivos.size} arquivos). Build disparado pelo push.")
        Repositorio.salvar(ctx, p)
        progresso("Enviado para $repo. O build comecou no GitHub Actions.")
    }

    data class EstadoBuild(val estado: String, val conclusao: String, val url: String, val id: Long)

    fun estadoBuild(ctx: Context, p: Projeto): EstadoBuild? {
        val token = Ia.lerSegredo(ctx, "github") ?: return null
        val repo = p.repoGithub.trim().removePrefix("https://github.com/").trim('/')
        val (codigo, resposta) = github(token, "GET", "/repos/$repo/actions/runs?per_page=1")
        if (codigo != 200) return null
        val run = JSONObject(resposta).optJSONArray("workflow_runs")?.optJSONObject(0) ?: return null
        return EstadoBuild(run.optString("status"), run.optString("conclusion"),
            run.optString("html_url"), run.optLong("id"))
    }

    /** Trecho do erro do build: baixa o log (zip) e fica com as linhas de erro. */
    fun erroDoBuild(ctx: Context, p: Projeto, runId: Long): String {
        val token = Ia.lerSegredo(ctx, "github") ?: return ""
        val repo = p.repoGithub.trim().removePrefix("https://github.com/").trim('/')
        val conexao = URL("https://api.github.com/repos/$repo/actions/runs/$runId/logs")
            .openConnection() as HttpURLConnection
        conexao.connectTimeout = 20000; conexao.readTimeout = 60000
        conexao.setRequestProperty("Authorization", "Bearer $token")
        conexao.setRequestProperty("User-Agent", "Crafting")
        if (conexao.responseCode !in 200..299) return ""
        val linhasErro = mutableListOf<String>()
        ZipInputStream(conexao.inputStream).use { zip ->
            var entrada = zip.nextEntry
            while (entrada != null) {
                val texto = zip.readBytes().toString(Charsets.UTF_8)
                texto.lines().forEach { linha ->
                    val limpa = linha.replace(Regex("^\\S+Z\\s+"), "")
                    if (limpa.contains("e: ") || limpa.contains("error:", true) ||
                        limpa.contains("FAILED") || limpa.contains("Unresolved reference"))
                        linhasErro.add(limpa.trim())
                }
                entrada = zip.nextEntry
            }
        }
        return linhasErro.distinct().take(40).joinToString("\n").take(5000)
    }

    /** Loop honesto: espera o build, se falhar a IA corrige 1 arquivo e reenvia. Maximo 3 voltas. */
    fun acompanharECorrigir(ctx: Context, p: Projeto, progresso: (String) -> Unit) {
        for (volta in 1..3) {
            var estado: EstadoBuild? = null
            for (tentativa in 1..40) { // ate ~20 minutos por volta
                estado = estadoBuild(ctx, p)
                if (estado == null) { progresso("Sem build ainda no GitHub..."); Thread.sleep(15000); continue }
                progresso("Build: ${estado.estado}${if (estado.conclusao.isNotBlank()) " - " + estado.conclusao else ""} (volta $volta/3)")
                if (estado.estado == "completed") break
                Thread.sleep(30000)
            }
            val fim = estado ?: throw IllegalStateException("Nenhum build encontrado. Envie o código primeiro.")
            if (fim.conclusao == "success") {
                registrar(p, "Build aprovado no GitHub Actions: ${fim.url}")
                Repositorio.salvar(ctx, p)
                progresso("Build aprovado! APK no artefato do Actions: ${fim.url}")
                return
            }
            if (fim.estado != "completed") {
                progresso("Build ainda rodando. Toque de novo mais tarde para continuar acompanhando.")
                return
            }
            val erro = erroDoBuild(ctx, p, fim.id)
            registrar(p, "Build falhou (volta $volta). Erro: " + erro.take(600))
            Repositorio.salvar(ctx, p)
            if (erro.isBlank()) { progresso("Build falhou, mas não consegui ler o log. Veja: ${fim.url}"); return }
            progresso("Build falhou. Pedindo correção para a IA...")
            corrigirComIa(ctx, p, erro)
            progresso("Correcao aplicada. Reenviando...")
            enviarGithub(ctx, p, progresso)
        }
        progresso("3 voltas de correção feitas e o build ainda não aprovou. Veja o registro e o Actions.")
    }

    private fun corrigirComIa(ctx: Context, p: Projeto, erro: String) {
        val raiz = Repositorio.pastaCodigo(ctx, p)
        val arquivos = raiz.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .map { it.relativeTo(raiz).path.replace('\\', '/') }.sorted().toList()
        // Arquivo citado no erro vem inteiro; os outros, so o nome.
        val citado = arquivos.firstOrNull { erro.contains(it.substringAfterLast('/')) }
        val conteudoCitado = citado?.let { File(raiz, it).readText().take(9000) }.orEmpty()
        val instrucao = """
            Um build Android (Kotlin, sem AndroidX/Compose) falhou. Corrija UM arquivo.
            Responda neste formato exato, sem explicacao:
            // arquivo: caminho/do/arquivo.kt
            <codigo Kotlin completo e corrigido do arquivo>
            Regras: package ${pacoteClone(p)}; so Android SDK e Kotlin padrao;
            mantenha o contrato (object e funcoes publicas) do arquivo.
            Arquivos do projeto: ${arquivos.joinToString(", ")}
            ERRO DO BUILD:
            $erro
            ${if (citado != null) "ARQUIVO CITADO NO ERRO ($citado):\n$conteudoCitado" else ""}
        """.trimIndent()
        val resposta = Ia.perguntar(ctx, instrucao)
        val primeira = resposta.lines().firstOrNull { it.trim().startsWith("// arquivo:") }
            ?: throw IllegalStateException("A IA não indicou o arquivo da correção.")
        val caminho = primeira.substringAfter("// arquivo:").trim()
        if (caminho !in arquivos) throw IllegalStateException("A IA indicou arquivo fora do projeto: $caminho")
        val codigo = limparCodigo(resposta.substringAfter(primeira))
        if (!codigo.contains("package " + pacoteClone(p)))
            throw IllegalStateException("Correcao da IA fora do contrato; nada foi alterado.")
        escrever(raiz, caminho, codigo.trim() + "\n")
        registrar(p, "IA corrigiu $caminho a partir do erro do build.")
        Repositorio.salvar(ctx, p)
    }
}

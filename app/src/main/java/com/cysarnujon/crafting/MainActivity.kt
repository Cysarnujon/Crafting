package com.cysarnujon.crafting

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Bundle
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.widget.CheckBox
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Toast
import java.io.File
import kotlin.concurrent.thread

class MainActivity : Activity() {
    private var projetos = mutableListOf<Projeto>()
    private var atual: Projeto? = null
    private var aba = "Estudo"
    private var buscaApps = ""

    companion object {
        private const val PEDIR_APK = 10
        private const val PEDIR_PRINTS = 11
        private const val PEDIR_PASTA = 12
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        projetos = Repositorio.listar(this)
        tratarCompartilhado(intent)
        mostrarInicio()
        if (Atualizacao.deveVerificarHoje(this)) verificarAtualizacao(silencioso = true)
    }

    override fun onResume() {
        super.onResume()
        // Voltou pro Crafting: importa a captura sozinho, sem passo manual.
        val p = atual
        if (p != null && p.pacote.isNotBlank()) {
            val (telas, prints) = importarCaptura(p, silencioso = true)
            if (telas > 0 || prints > 0) {
                aviso("Captura importada sozinha: $telas tela(s) e $prints print(s)")
                mostrarProjeto()
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        tratarCompartilhado(intent)
    }

    private fun tratarCompartilhado(intent: Intent?) {
        if (intent?.action != Intent.ACTION_SEND) return
        @Suppress("DEPRECATION")
        val uri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM) ?: return
        estudarUri(uri)
    }

    private fun aviso(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun tela(conteudo: LinearLayout) {
        val rolagem = ScrollView(this).apply { setBackgroundColor(Tema.fundo); isFillViewport = true }
        conteudo.setPadding(dp(18), dp(18), dp(18), dp(28))
        rolagem.addView(conteudo, LinearLayout.LayoutParams(-1, -2))
        setContentView(rolagem)
    }

    private fun coluna() = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun cabecalho(c: LinearLayout, titulo: String, subtitulo: String) {
        c.addView(texto("Crafting", 13f, Tema.verde, true))
        c.addView(texto(titulo, 28f, Tema.texto, true))
        if (subtitulo.isNotBlank()) c.addView(texto(subtitulo, 14f, Tema.suave))
        c.espaco(this, 16)
    }

    // ---------- Inicio ----------
    fun mostrarInicio() {
        atual = null
        val c = coluna()
        cabecalho(c, "Clonador clean-room", "Estudar um aplicativo por fora, mapear e reconstruir do zero, com nome e visual próprios.")
        val novo = cartao()
        novo.addView(texto("Novo estudo", 18f, Tema.texto, true))
        novo.addView(texto("Escolha o alvo. O Crafting lê só a estrutura pública: pacote, versão, permissões, componentes e recursos.", 14f, Tema.suave))
        novo.espaco(this)
        novo.linhaBotoes(this,
            botao("App instalado", true) { mostrarAppsInstalados() },
            botao("APK / APKS") { pedirArquivo() })
        novo.espaco(this, 8)
        novo.addView(botao("Estudo manual (só prints)") {
            val campo = campo("Nome do aplicativo alvo")
            AlertDialog.Builder(this).setTitle("Estudo manual").setView(campo)
                .setPositiveButton("Criar") { _, _ ->
                    val nome = campo.text.toString().trim()
                    if (nome.isBlank()) aviso("Escreva o nome do alvo") else {
                        val p = Projeto(Repositorio.novoId(), nome)
                        p.origem = "Manual, por prints"
                        Automacao.automatizar(p)
                        projetos.add(0, p); Repositorio.salvar(this, p); abrirProjeto(p)
                    }
                }.setNegativeButton("Cancelar", null).show()
        })
        c.addView(novo)
        c.espaco(this, 18)
        c.addView(texto("Estudos (${projetos.size})", 18f, Tema.texto, true))
        c.espaco(this, 8)
        if (projetos.isEmpty()) {
            val vazio = cartao()
            vazio.addView(texto("Nenhum estudo ainda.", 15f, Tema.texto, true))
            vazio.addView(texto("Comece por um aplicativo instalado ou por um APK/APKS. Depois mande os prints das telas e mapeie telas, funções e dados.", 14f, Tema.suave))
            c.addView(vazio)
        }
        projetos.forEach { p ->
            val cartao = cartao()
            cartao.addView(texto(p.nome, 17f, Tema.texto, true))
            val detalhe = listOf(p.origem, p.pacote, p.versao).filter { it.isNotBlank() }.joinToString(" - ")
            if (detalhe.isNotBlank()) cartao.addView(texto(detalhe, 13f, Tema.suave))
            cartao.addView(texto("${p.prints.size} prints - ${p.mapa.size} itens no mapa - ${p.comparacao.count { it.feito }}/${p.comparacao.size} na comparação", 13f, Tema.verde))
            cartao.espaco(this, 8)
            cartao.linhaBotoes(this,
                botao("Abrir", true) { abrirProjeto(p) },
                botao("Apagar") {
                    AlertDialog.Builder(this).setTitle("Apagar estudo?")
                        .setMessage("Apaga o estudo de ${p.nome}, prints e mapa. Não tem volta.")
                        .setPositiveButton("Apagar") { _, _ ->
                            Repositorio.apagar(this, p); projetos.remove(p); mostrarInicio()
                        }.setNegativeButton("Cancelar", null).show()
                })
            c.addView(cartao); c.espaco(this, 10)
        }
        c.espaco(this, 6)
        val atualizacao = cartao()
        atualizacao.addView(texto("Atualizar o Crafting", 16f, Tema.texto, true))
        atualizacao.addView(texto("Versão instalada: ${Atualizacao.versaoAtual(this)}. Olha no GitHub se saiu versão nova, baixa e instala por cima.", 14f, Tema.suave))
        atualizacao.espaco(this, 8)
        atualizacao.addView(botao("Verificar atualizacao", true) { verificarAtualizacao(silencioso = false) })
        c.addView(atualizacao); c.espaco(this, 10)
        val regra = cartao()
        regra.addView(texto("Regra clean-room", 16f, Tema.amarelo, true))
        regra.addView(texto("Reconstruir o que o aplicativo faz, nunca o que ele possui: sem código, logo, nome, texto ou conteúdo do original.", 14f, Tema.suave))
        c.addView(regra)
        tela(c)
    }

    private fun verificarAtualizacao(silencioso: Boolean) {
        if (!silencioso) aviso("Procurando versão nova...")
        thread {
            val nova = runCatching { Atualizacao.verificar(this) }.getOrNull()
            runOnUiThread {
                if (nova == null) {
                    if (!silencioso) aviso("Já esta na versão mais nova (${Atualizacao.versaoAtual(this)})")
                } else {
                    AlertDialog.Builder(this)
                        .setTitle("Crafting ${nova.versao} disponível")
                        .setMessage("Você esta na ${Atualizacao.versaoAtual(this)}. Baixar (${tamanhoLegivel(nova.tamanho)}) e instalar por cima?")
                        .setPositiveButton("Atualizar") { _, _ -> baixarAtualizacao(nova) }
                        .setNegativeButton("Depois", null).show()
                }
            }
        }
    }

    private fun baixarAtualizacao(nova: Atualizacao.VersaoNova) {
        val dialogo = AlertDialog.Builder(this)
            .setTitle("Baixando Crafting ${nova.versao}")
            .setMessage("0%").setCancelable(false).show()
        thread {
            val resultado = runCatching {
                Atualizacao.baixar(this, nova) { pct ->
                    runOnUiThread { dialogo.setMessage(if (pct >= 0) "$pct%" else "Baixando...") }
                }
            }
            runOnUiThread {
                dialogo.dismiss()
                resultado.onSuccess { arquivo ->
                    runCatching { Atualizacao.instalar(this, arquivo) }
                        .onFailure { aviso("Baixou, mas não abriu a instalação: ${it.message}") }
                }.onFailure { aviso("Não consegui baixar: ${it.message}") }
            }
        }
    }

    private fun mostrarAppsInstalados() {
        val c = coluna()
        cabecalho(c, "App instalado", "Toque num aplicativo para estudar a estrutura dele.")
        c.addView(botao("Voltar") { mostrarInicio() }); c.espaco(this)
        val busca = campo("Buscar aplicativo", buscaApps)
        c.addView(busca); c.espaco(this, 8)
        c.addView(botao("Buscar", true) { buscaApps = busca.text.toString(); mostrarAppsInstalados() })
        c.espaco(this, 14)
        val apps = Estudo.appsInstalados(this).filter {
            buscaApps.isBlank() || it.nome.contains(buscaApps, true) || it.pacote.contains(buscaApps, true)
        }
        c.addView(texto("${apps.size} aplicativos", 14f, Tema.suave)); c.espaco(this, 8)
        apps.take(200).forEach { app ->
            val cartao = cartao()
            cartao.addView(texto(app.nome, 16f, Tema.texto, true))
            cartao.addView(texto("${app.pacote} - ${app.versao}", 12f, Tema.suave))
            cartao.setOnClickListener {
                runCatching { Estudo.estudarInstalado(this, app.pacote) }
                    .onSuccess { p ->
                        Automacao.automatizar(p); projetos.add(0, p)
                        Repositorio.salvar(this, p); abrirProjeto(p)
                    }
                    .onFailure { aviso("Não consegui estudar: ${it.message}") }
            }
            c.addView(cartao); c.espaco(this, 8)
        }
        tela(c)
    }

    private fun pedirArquivo() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf(
                "application/vnd.android.package-archive", "application/octet-stream", "application/zip", "*/*"))
        }
        startActivityForResult(intent, PEDIR_APK)
    }

    private fun nomeDoUri(uri: Uri): String {
        var nome = "arquivo.apk"
        contentResolver.query(uri, null, null, null, null)?.use { cursor ->
            val indice = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (indice >= 0 && cursor.moveToFirst()) nome = cursor.getString(indice) ?: nome
        }
        return nome
    }

    private fun estudarUri(uri: Uri) {
        aviso("Estudando o pacote...")
        thread {
            val resultado = runCatching {
                val nome = nomeDoUri(uri)
                val destino = File(cacheDir, "alvo-" + nome.replace(Regex("[^A-Za-z0-9._-]"), "_"))
                contentResolver.openInputStream(uri)?.use { entrada ->
                    destino.outputStream().use { entrada.copyTo(it) }
                } ?: throw IllegalStateException("Não consegui abrir o arquivo")
                Estudo.estudarArquivo(this, destino, nome)
            }
            runOnUiThread {
                resultado.onSuccess { p ->
                    Automacao.automatizar(p); projetos.add(0, p)
                    Repositorio.salvar(this, p); abrirProjeto(p)
                }.onFailure { aviso("Não consegui estudar: ${it.message}") }
            }
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (resultCode != RESULT_OK || data == null) return
        when (requestCode) {
            PEDIR_APK -> data.data?.let { estudarUri(it) }
            PEDIR_PASTA -> data.data?.let { importarPasta(it) }
            PEDIR_PRINTS -> {
                val p = atual ?: return
                val uris = mutableListOf<Uri>()
                data.clipData?.let { clip -> for (i in 0 until clip.itemCount) uris.add(clip.getItemAt(i).uri) }
                if (uris.isEmpty()) data.data?.let { uris.add(it) }
                thread {
                    var adicionados = 0
                    uris.forEach { uri ->
                        runCatching {
                            val destino = File(Repositorio.pastaPrints(this, p),
                                "print-" + System.currentTimeMillis() + "-" + adicionados + ".img")
                            contentResolver.openInputStream(uri)?.use { entrada ->
                                destino.outputStream().use { entrada.copyTo(it) }
                            }
                            val nomeTela = nomeDoUri(uri).substringBeforeLast('.')
                                .replace(Regex("[-_]+"), " ").trim()
                                .takeIf { it.isNotBlank() && !it.all { ch -> ch.isDigit() } }
                                ?: "Tela ${p.prints.size + 1}"
                            p.prints.add(PrintItem(destino.name, nomeTela))
                            if (p.mapa.none { it.tipo == "Tela" && it.nome.equals(nomeTela, true) }) {
                                p.mapa.add(MapaItem("Tela", nomeTela, "Automático: print importado."))
                            }
                            adicionados++
                        }
                    }
                    Automacao.automatizar(p)
                    Repositorio.salvar(this, p)
                    runOnUiThread { aviso("$adicionados print(s) recebido(s), mapa e plano atualizados"); mostrarProjeto() }
                }
            }
        }
    }

    private fun importarPasta(arvore: Uri) {
        val p = atual ?: return
        aviso("Importando prints da pasta...")
        thread {
            var adicionados = 0
            runCatching {
                val docId = DocumentsContract.getTreeDocumentId(arvore)
                val filhos = DocumentsContract.buildChildDocumentsUriUsingTree(arvore, docId)
                contentResolver.query(filhos, arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
                    while (cursor.moveToNext()) {
                        val id = cursor.getString(0); val nome = cursor.getString(1) ?: ""
                        val tipo = cursor.getString(2) ?: ""
                        if (!tipo.startsWith("image/")) continue
                        val uri = DocumentsContract.buildDocumentUriUsingTree(arvore, id)
                        runCatching {
                            val destino = File(Repositorio.pastaPrints(this, p),
                                "print-" + System.currentTimeMillis() + "-" + adicionados + ".img")
                            contentResolver.openInputStream(uri)?.use { entrada ->
                                destino.outputStream().use { entrada.copyTo(it) }
                            }
                            val nomeTela = nome.substringBeforeLast('.')
                                .replace(Regex("[-_]+"), " ").trim()
                                .takeIf { it.isNotBlank() && !it.all { ch -> ch.isDigit() } }
                                ?: "Tela ${p.prints.size + 1}"
                            p.prints.add(PrintItem(destino.name, nomeTela))
                            if (p.mapa.none { it.tipo == "Tela" && it.nome.equals(nomeTela, true) }) {
                                p.mapa.add(MapaItem("Tela", nomeTela, "Automático: print importado da pasta."))
                            }
                            adicionados++
                        }
                    }
                }
            }
            Automacao.automatizar(p); Repositorio.salvar(this, p)
            runOnUiThread {
                aviso(if (adicionados > 0) "$adicionados print(s) importado(s), mapa e plano atualizados"
                      else "Nenhuma imagem nessa pasta")
                mostrarProjeto()
            }
        }
    }

    private fun importarCaptura(p: Projeto, silencioso: Boolean = false): Pair<Int, Int> {
        if (p.pacote.isBlank()) {
            if (!silencioso) aviso("Este estudo não tem pacote. Use app instalado ou APK.")
            return 0 to 0
        }
        val pasta = Captura.pasta(this, p.pacote)
        val registros = pasta.listFiles { f -> f.extension == "json" }?.sortedBy { it.name }.orEmpty()
        val prefs = getSharedPreferences("captura-importada", MODE_PRIVATE)
        val jaImportados = prefs.getStringSet(p.pacote, emptySet())?.toMutableSet() ?: mutableSetOf()
        val novos = registros.filter { it.name !in jaImportados }
        if (novos.isEmpty()) {
            if (!silencioso) aviso(
                if (registros.isEmpty()) "Nenhuma tela capturada ainda. Ligue a captura, abra o ${p.nome} e navegue nele."
                else "Nada novo pra importar: ${registros.size} tela(s) já estão no estudo.")
            return 0 to 0
        }
        var telas = 0; var prints = 0
        novos.forEach { arquivo ->
            jaImportados.add(arquivo.name)
            runCatching {
                val json = org.json.JSONObject(arquivo.readText())
                val textos = json.optJSONArray("textos")
                val lista = mutableListOf<String>()
                if (textos != null) for (i in 0 until textos.length()) lista.add(textos.optString(i))
                val titulo = lista.firstOrNull { it.length in 3..40 }
                    ?: "Tela capturada ${p.prints.size + 1}"
                if (p.mapa.none { it.tipo == "Tela" && it.nome.equals(titulo, true) }) {
                    p.mapa.add(MapaItem("Tela", titulo,
                        "Automático (captura): " + lista.take(14).joinToString(" | ")))
                    telas++
                }
                lista.filter { it.length in 3..30 }.take(20).forEach { texto ->
                    if (p.mapa.none { it.tipo == "Função" && it.nome.equals(texto, true) }) {
                        p.mapa.add(MapaItem("Função", texto, "Automático (captura): texto visível na tela $titulo."))
                    }
                }
                val png = File(pasta, arquivo.nameWithoutExtension + ".png")
                if (png.exists() && p.prints.none { it.arquivo == png.name }) {
                    val destino = File(Repositorio.pastaPrints(this, p), png.name)
                    png.copyTo(destino, overwrite = true)
                    p.prints.add(PrintItem(destino.name, titulo, "Captura automática"))
                    prints++
                }
            }
        }
        prefs.edit().putStringSet(p.pacote, jaImportados).apply()
        Automacao.automatizar(p); salvar()
        if (!silencioso) {
            mostrarProjeto()
            aviso("Captura importada: $telas tela(s) e $prints print(s). Mapa e plano atualizados.")
        }
        return telas to prints
    }

    // ---------- Projeto ----------
    fun abrirProjeto(p: Projeto) {
        atual = p; aba = "Estudo"
        if (p.pacote.isNotBlank()) Captura.definirAlvo(this, p.pacote)
        mostrarProjeto()
    }

    private fun salvar() { atual?.let { Repositorio.salvar(this, it) } }

    fun mostrarProjeto() {
        val p = atual ?: return mostrarInicio()
        val c = coluna()
        cabecalho(c, p.nome, listOf(p.origem, p.pacote, p.versao).filter { it.isNotBlank() }.joinToString(" - "))
        c.addView(botao("Voltar aos estudos") { mostrarInicio() }); c.espaco(this, 12)
        val abas = listOf("Estudo", "Prints", "Mapa", "Plano", "Construir", "Comparar", "IA")
        var i = 0
        while (i < abas.size) {
            val grupo = abas.subList(i, minOf(i + 3, abas.size))
            c.linhaBotoes(this, *grupo.map { nome -> botao(nome, nome == aba) { aba = nome; mostrarProjeto() } }.toTypedArray())
            c.espaco(this, 8); i += 3
        }
        c.espaco(this, 6)
        when (aba) {
            "Estudo" -> abaEstudo(c, p)
            "Prints" -> abaPrints(c, p)
            "Mapa" -> abaMapa(c, p)
            "Plano" -> abaPlano(c, p)
            "Construir" -> abaConstruir(c, p)
            "Comparar" -> abaComparar(c, p)
            "IA" -> abaIa(c, p)
        }
        tela(c)
    }

    private fun abaEstudo(c: LinearLayout, p: Projeto) {
        val cartao = cartao()
        cartao.addView(texto("Estrutura do alvo", 17f, Tema.texto, true))
        cartao.addView(texto(
            if (p.estudo.isBlank()) "Sem estudo de estrutura. Este estudo nasceu manual: mande prints e mapeie as telas."
            else p.estudo, 13f, Tema.suave))
        c.addView(cartao); c.espaco(this)
        val fluxo = cartao()
        fluxo.addView(texto("Proximos passos", 17f, Tema.texto, true))
        fluxo.addView(texto("O mapa e o plano já nascem automáticos do estudo. Para as telas internas: captura automática ou prints na aba Prints.", 14f, Tema.suave))
        fluxo.espaco(this)
        fluxo.addView(botao("Automatizar agora (mapa + plano, sem IA)", true) {
            val novos = Automacao.automatizar(p); salvar(); mostrarProjeto()
            aviso("Pronto: $novos item(ns) novos no mapa e plano gerado")
        })
        fluxo.espaco(this, 8)
        fluxo.linhaBotoes(this,
            botao("Mandar prints") { aba = "Prints"; mostrarProjeto() },
            botao("Ver mapa") { aba = "Mapa"; mostrarProjeto() })
        c.addView(fluxo)
    }

    private fun abaPrints(c: LinearLayout, p: Projeto) {
        val automatico = cartao()
        automatico.addView(texto("Captura automática", 17f, Tema.texto, true))
        automatico.addView(texto(
            if (Captura.ativa(this)) "Ligada. Toque em Abrir o alvo e navegue no ${p.nome}: cada tela vira print sozinha, tem botão flutuante Capturar por cima dele, e ao voltar pra cá importa tudo sozinho."
            else "Ligue a acessibilidade do Crafting uma vez. Depois é só navegar no ${p.nome}: cada tela vira print sozinha e importa sozinha ao voltar, sem você mandar nada.",
            14f, Tema.suave))
        automatico.espaco(this, 8)
        automatico.addView(texto(Captura.diagnostico(this, p.pacote), 13f, Tema.verde))
        automatico.espaco(this, 8)
        automatico.linhaBotoes(this,
            botao(if (Captura.ativa(this)) "Abrir o alvo" else "Ligar captura", true) {
                if (p.pacote.isNotBlank()) Captura.definirAlvo(this, p.pacote)
                if (Captura.ativa(this)) {
                    val abrir = packageManager.getLaunchIntentForPackage(p.pacote)
                    if (abrir != null) startActivity(abrir)
                    else aviso("Não consegui abrir o ${p.nome}. Abra você e navegue nele.")
                } else {
                    aviso("Ligue: Crafting - captura automática")
                    runCatching { startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)) }
                }
            },
            botao("Atualizar diagnóstico") { mostrarProjeto() })
        c.addView(automatico); c.espaco(this)
        c.linhaBotoes(this,
            botao("Importar de uma pasta") {
                startActivityForResult(Intent(Intent.ACTION_OPEN_DOCUMENT_TREE), PEDIR_PASTA)
            },
            botao("Receber prints") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE); type = "image/*"
                putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
            }
            startActivityForResult(intent, PEDIR_PRINTS)
            })
        c.espaco(this)
        if (p.prints.isEmpty()) {
            val vazio = cartao()
            vazio.addView(texto("Nenhum print ainda.", 15f, Tema.texto, true))
            vazio.addView(texto("Mande a tela inicial inteira, adicionar, detalhe, configurações e cada tela importante do alvo. Anote o nome da tela em cada print.", 14f, Tema.suave))
            c.addView(vazio)
        }
        p.prints.toList().forEachIndexed { indice, print ->
            val cartao = cartao()
            cartao.addView(texto("Print ${indice + 1}", 16f, Tema.texto, true))
            val arquivo = File(Repositorio.pastaPrints(this, p), print.arquivo)
            if (arquivo.exists()) {
                val bitmap = runCatching {
                    val opcoes = BitmapFactory.Options().apply { inSampleSize = 2 }
                    BitmapFactory.decodeFile(arquivo.absolutePath, opcoes)
                }.getOrNull()
                if (bitmap != null) {
                    val imagem = ImageView(this).apply {
                        setImageBitmap(bitmap); adjustViewBounds = true
                        scaleType = ImageView.ScaleType.FIT_CENTER
                    }
                    cartao.addView(imagem, LinearLayout.LayoutParams(-1, dp(420)))
                    cartao.espaco(this, 8)
                }
            }
            val campoTela = campo("Nome da tela", print.tela)
            val campoNota = campo("O que esta tela mostra / faz", print.nota, 2)
            cartao.addView(campoTela); cartao.espaco(this, 8); cartao.addView(campoNota)
            cartao.espaco(this, 8)
            cartao.linhaBotoes(this,
                botao("Salvar anotacao", true) {
                    print.tela = campoTela.text.toString().trim()
                    print.nota = campoNota.text.toString().trim()
                    if (print.tela.isNotBlank() && p.mapa.none { it.tipo == "Tela" && it.nome.equals(print.tela, true) }) {
                        p.mapa.add(MapaItem("Tela", print.tela, print.nota))
                    }
                    salvar(); aviso("Anotacao salva")
                },
                botao("Apagar print") {
                    arquivo.delete(); p.prints.remove(print); salvar(); mostrarProjeto()
                })
            c.addView(cartao); c.espaco(this, 10)
        }
    }

    private fun abaMapa(c: LinearLayout, p: Projeto) {
        c.addView(botao("Gerar mapa automático do estudo", true) {
            val novos = Automacao.automatizar(p); salvar(); mostrarProjeto()
            aviso("$novos item(ns) novos no mapa")
        })
        c.espaco(this)
        listOf("Tela", "Função", "Dado").forEach { tipo ->
            val itens = p.mapa.filter { it.tipo == tipo }
            c.addView(texto(when (tipo) { "Tela" -> "Telas"; "Função" -> "Funções"; else -> "Dados" } + " (${itens.size})", 17f, Tema.texto, true))
            c.espaco(this, 6)
            itens.forEach { item ->
                val cartao = cartao()
                cartao.addView(texto(item.nome, 15f, Tema.texto, true))
                if (item.detalhe.isNotBlank()) cartao.addView(texto(item.detalhe, 13f, Tema.suave))
                cartao.espaco(this, 6)
                cartao.addView(botao("Apagar") { p.mapa.remove(item); salvar(); mostrarProjeto() })
                c.addView(cartao); c.espaco(this, 8)
            }
            val campoNome = campo("Nova ${tipo.lowercase()}")
            val campoDetalhe = campo("Detalhe (o que faz / o que guarda)")
            c.addView(campoNome); c.espaco(this, 6); c.addView(campoDetalhe); c.espaco(this, 6)
            c.addView(botao("Adicionar ${tipo.lowercase()}", true) {
                val nome = campoNome.text.toString().trim()
                if (nome.isBlank()) aviso("Escreva o nome") else {
                    p.mapa.add(MapaItem(tipo, nome, campoDetalhe.text.toString().trim()))
                    salvar(); mostrarProjeto()
                }
            })
            c.espaco(this, 16)
        }
    }

    private fun abaPlano(c: LinearLayout, p: Projeto) {
        c.linhaBotoes(this,
            botao("Gerar plano automático", true) { Automacao.automatizar(p); salvar(); mostrarProjeto() },
            botao("Compartilhar") {
                if (p.plano.isBlank()) p.plano = Plano.gerar(p)
                salvar()
                startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "Plano de reconstrução - ${p.nome}")
                    putExtra(Intent.EXTRA_TEXT, p.plano)
                }, "Compartilhar plano"))
            })
        c.espaco(this)
        val cartao = cartao()
        cartao.addView(texto(if (p.plano.isBlank()) Plano.gerar(p) else p.plano, 13f, Tema.suave))
        c.addView(cartao)
    }


    private fun abaConstruir(c: LinearLayout, p: Projeto) {
        val cartao = cartao()
        cartao.addView(texto("Construir: desativado por enquanto", 17f, Tema.amarelo, true))
        cartao.addView(texto("Decisão do Fernando: a IA não constroi o aplicativo dentro do Crafting por enquanto. O Crafting faz as 6 etapas - estudar, prints, mapa, plano, comparar e IA de análise - e gera um pacote completo e organizado para enviar certinho para o Ujon construir.", 14f, Tema.suave))
        c.addView(cartao); c.espaco(this)

        val pacote = cartao()
        pacote.addView(texto("Pacote completo para o Ujon", 17f, Tema.texto, true))
        pacote.addView(texto("Um zip organizado com: estudo da estrutura, todos os prints, mapa de telas/funções/dados, plano de reconstrução, comparação, esqueleto do projeto novo e instruções. Compartilhe e envie para o Ujon na conversa.", 14f, Tema.suave))
        pacote.espaco(this)
        val estado = texto(p.registroConstrucao.ifBlank { "Nenhum pacote gerado ainda." }, 13f, Tema.suave)
        pacote.addView(botao("Gerar e compartilhar pacote completo", true) {
            estado.text = "Montando o pacote..."
            thread {
                val r = runCatching { Construcao.exportarPacote(this, p) }
                runOnUiThread {
                    r.onSuccess { arquivo ->
                        estado.text = p.registroConstrucao
                        val uri = Uri.parse("content://${packageName}.arquivos/${arquivo.name}")
                        runCatching {
                            startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).apply {
                                type = "application/zip"
                                putExtra(Intent.EXTRA_STREAM, uri)
                                putExtra(Intent.EXTRA_SUBJECT, "Crafting - pacote completo: ${p.nome}")
                                putExtra(Intent.EXTRA_TEXT, "Ujon, pacote completo do estudo ${p.nome}: estudo, prints, mapa, plano e esqueleto. Construa a reconstrução clean-room a partir dele.")
                                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                            }, "Enviar pacote para o Ujon"))
                        }.onFailure { aviso("Pacote gerado, mas não abriu o compartilhar: ${it.message}") }
                    }.onFailure { estado.text = "Não deu: ${it.message}" }
                }
            }
        })
        pacote.espaco(this, 8)
        pacote.addView(estado)
        c.addView(pacote); c.espaco(this)

        val desativado = cartao()
        desativado.addView(texto("Construção por IA (desativada)", 15f, Tema.suave, true))
        desativado.addView(texto("Gerar código com IA, enviar pro GitHub e corrigir build ficam desligados até o Fernando liberar. O pacote acima é o caminho atual.", 13f, Tema.suave))
        desativado.espaco(this, 8)
        desativado.linhaBotoes(this,
            botao("Gerar código com IA") { aviso("Desativado por enquanto. Use o pacote completo para o Ujon.") },
            botao("Enviar pro GitHub") { aviso("Desativado por enquanto. Use o pacote completo para o Ujon.") })
        c.addView(desativado)
    }

    private fun abaComparar(c: LinearLayout, p: Projeto) {
        Automacao.automatizar(p)
        val feitos = p.comparacao.count { it.feito }
        c.addView(texto("$feitos de ${p.comparacao.size} conferidos", 16f, Tema.verde, true))
        c.espaco(this)
        p.comparacao.forEach { item ->
            val caixa = CheckBox(this).apply {
                text = item.nome; isChecked = item.feito; textSize = 15f
                setTextColor(Tema.texto); buttonTintList = android.content.res.ColorStateList.valueOf(Tema.verde)
                setPadding(dp(8), dp(10), dp(8), dp(10))
                background = fundoArredondado(Tema.cartao, 14f, Tema.linha)
                setOnCheckedChangeListener { _, marcado -> item.feito = marcado; salvar() }
            }
            c.addView(caixa, LinearLayout.LayoutParams(-1, -2)); c.espaco(this, 8)
        }
        c.addView(texto("Compare a reconstrução com os prints, tela por tela. So marque o que você viu funcionando no aparelho.", 13f, Tema.suave))
    }

    private fun abaIa(c: LinearLayout, p: Projeto) {
        val provedorAtual = Ia.provedor(this)
        val cartao = cartao()
        cartao.addView(texto("IA opcional", 17f, Tema.texto, true))
        cartao.addView(texto("Gemini ou NVIDIA, uma ativa por vez, sem ordem automática. A chave fica criptografada só neste aparelho. Sem chave, tudo funciona no modo local.", 14f, Tema.suave))
        cartao.espaco(this)
        cartao.linhaBotoes(this,
            botao("Gemini", provedorAtual == "Gemini") { Ia.definirProvedor(this, "Gemini"); mostrarProjeto() },
            botao("NVIDIA", provedorAtual == "NVIDIA") { Ia.definirProvedor(this, "NVIDIA"); mostrarProjeto() })
        cartao.espaco(this)
        cartao.addView(texto(
            if (Ia.temChave(this, provedorAtual)) "Chave do $provedorAtual salva neste aparelho."
            else "Sem chave do $provedorAtual ainda.", 13f, Tema.verde))
        val campoChave = campo("Cole a chave do $provedorAtual")
        cartao.espaco(this, 8); cartao.addView(campoChave); cartao.espaco(this, 8)
        cartao.linhaBotoes(this,
            botao("Salvar chave", true) {
                Ia.salvarChave(this, provedorAtual, campoChave.text.toString())
                aviso("Chave salva só neste aparelho"); mostrarProjeto()
            },
            botao("Apagar chave") { Ia.salvarChave(this, provedorAtual, ""); mostrarProjeto() })
        c.addView(cartao); c.espaco(this)
        val analise = cartao()
        analise.addView(texto("Análise do estudo", 17f, Tema.texto, true))
        analise.addView(texto("A IA lê o estudo e o mapa e aponta telas, funções e dados que provavelmente faltam, riscos e ordem de construção.", 14f, Tema.suave))
        analise.espaco(this)
        val resultado = texto("", 13f, Tema.suave)
        analise.addView(botao("Analisar com $provedorAtual", true) {
            resultado.text = "Analisando..."
            thread {
                val r = runCatching { Ia.perguntar(this, Ia.instrucaoAnalise(p)) }
                runOnUiThread {
                    resultado.text = r.getOrElse { "Não deu: ${it.message}" }
                }
            }
        })
        analise.espaco(this); analise.addView(resultado)
        c.addView(analise)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (atual != null) mostrarInicio() else super.onBackPressed()
    }
}

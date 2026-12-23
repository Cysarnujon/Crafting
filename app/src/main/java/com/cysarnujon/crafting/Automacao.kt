package com.cysarnujon.crafting

// Automacao local, sem IA e sem chave: le o estudo da estrutura e gera
// sozinho o mapa inicial (telas, funcoes e dados) e o plano.
object Automacao {

    private fun secao(estudo: String, titulo: String): List<String> {
        val linhas = estudo.lines()
        val itens = mutableListOf<String>()
        var dentro = false
        for (linha in linhas) {
            val l = linha.trim()
            if (l.startsWith(titulo)) { dentro = true; continue }
            if (dentro) {
                if (l.startsWith("- ")) itens.add(l.removePrefix("- ").trim())
                else if (l.isNotBlank() && !l.startsWith("-")) break
            }
        }
        return itens.filter { it.isNotBlank() && it != "nenhum" && it != "nenhuma" && !it.startsWith("...") }
    }

    private fun nomeBonito(bruto: String): String {
        var n = bruto.substringAfterLast('.')
        listOf("Activity", "Fragment", "Screen", "View", "Service", "Receiver", "Provider", "Widget")
            .forEach { if (n.length > it.length && n.endsWith(it)) n = n.removeSuffix(it) }
        // Main -> Inicio, separando CamelCase
        n = n.replace(Regex("(?<=[a-z0-9])(?=[A-Z])"), " ")
        return when (n.lowercase()) {
            "main", "home", "launcher", "splash" -> "Inicio"
            "settings", "config", "preferences" -> "Configuracoes"
            "login", "sign in", "auth" -> "Entrar"
            "detail", "details" -> "Detalhe"
            "search" -> "Busca"
            "profile" -> "Perfil"
            "list" -> "Lista"
            "edit", "editor" -> "Editar"
            "add", "create", "new" -> "Adicionar"
            else -> n.replaceFirstChar { it.uppercase() }
        }
    }

    private val funcoesPorPermissao = mapOf(
        "CAMERA" to ("Camera" to "Fotografar, escanear codigo de barras ou OCR, conforme o uso no alvo."),
        "RECORD_AUDIO" to ("Microfone" to "Gravar audio ou ditado por voz."),
        "ACCESS_FINE_LOCATION" to ("Localizacao" to "Usar a posicao do aparelho."),
        "ACCESS_COARSE_LOCATION" to ("Localizacao aproximada" to "Usar a posicao aproximada do aparelho."),
        "POST_NOTIFICATIONS" to ("Notificacoes" to "Avisar o usuario fora do aplicativo."),
        "SCHEDULE_EXACT_ALARM" to ("Lembretes na hora certa" to "Agendar alarmes e lembretes exatos."),
        "USE_EXACT_ALARM" to ("Lembretes na hora certa" to "Agendar alarmes e lembretes exatos."),
        "RECEIVE_BOOT_COMPLETED" to ("Voltar ao ligar o aparelho" to "Reagendar lembretes e servicos depois de reiniciar."),
        "USE_BIOMETRIC" to ("Bloqueio com biometria" to "Proteger o aplicativo com digital ou rosto."),
        "USE_FINGERPRINT" to ("Bloqueio com digital" to "Proteger o aplicativo com a digital."),
        "READ_EXTERNAL_STORAGE" to ("Ler arquivos" to "Importar arquivos do aparelho."),
        "WRITE_EXTERNAL_STORAGE" to ("Salvar arquivos" to "Exportar arquivos para o aparelho."),
        "READ_MEDIA_IMAGES" to ("Fotos do aparelho" to "Escolher fotos da galeria."),
        "FOREGROUND_SERVICE" to ("Trabalho em segundo plano" to "Continuar rodando com notificacao visivel."),
        "WAKE_LOCK" to ("Manter acordado" to "Nao deixar o aparelho dormir durante uma tarefa."),
        "VIBRATE" to ("Vibracao" to "Vibrar em avisos e toques."),
        "BLUETOOTH_CONNECT" to ("Bluetooth" to "Conectar em aparelhos Bluetooth."),
        "NFC" to ("NFC" to "Ler ou gravar etiquetas NFC."),
        "READ_CONTACTS" to ("Contatos" to "Ler os contatos do aparelho."),
        "CALL_PHONE" to ("Ligar" to "Fazer ligacoes pelo aplicativo."),
        "SEND_SMS" to ("SMS" to "Enviar mensagens SMS."),
        "BODY_SENSORS" to ("Sensores do corpo" to "Ler sensores de saude e movimento."),
        "ACTIVITY_RECOGNITION" to ("Reconhecer atividade" to "Detectar andar, correr e parar.")
    )

    private val dadosPorFuncao = listOf(
        "Camera" to "Fotos e arquivos gerados",
        "Notificacoes" to "Avisos agendados",
        "Lembretes na hora certa" to "Horarios dos lembretes",
        "Bloqueio com biometria" to "Ajuste de bloqueio",
        "Localizacao" to "Ultima posicao usada"
    )

    // Gera o mapa inicial a partir do estudo. Devolve quantos itens novos entraram.
    fun gerarMapa(p: Projeto): Int {
        if (p.estudo.isBlank()) return 0
        var novos = 0
        fun adicionar(tipo: String, nome: String, detalhe: String) {
            if (nome.isBlank()) return
            if (p.mapa.none { it.tipo == tipo && it.nome.equals(nome, true) }) {
                p.mapa.add(MapaItem(tipo, nome, detalhe)); novos++
            }
        }

        val atividades = secao(p.estudo, "Telas declaradas")
        val servicos = secao(p.estudo, "Servicos")
        val recebedores = secao(p.estudo, "Recebedores")
        val provedores = secao(p.estudo, "Provedores")
        val permissoes = secao(p.estudo, "Permissoes")

        val flutter = p.estudo.contains("Tecnologia provavel: Flutter")
        if (flutter || atividades.size <= 1) {
            // App de tela unica nativa: as telas internas vem dos prints/captura.
            listOf(
                "Inicio" to "Tela principal (confirmar com print ou captura automatica).",
                "Lista" to "Lista principal do conteudo (confirmar com print ou captura automatica).",
                "Detalhe" to "Detalhe de um item (confirmar com print ou captura automatica).",
                "Adicionar / Editar" to "Formulario de criacao e edicao (confirmar com print ou captura automatica).",
                "Busca" to "Buscar dentro do conteudo (confirmar com print ou captura automatica).",
                "Configuracoes" to "Ajustes do aplicativo (confirmar com print ou captura automatica)."
            ).forEach { adicionar("Tela", it.first, "Automatico: " + it.second) }
        } else {
            atividades.take(60).forEach {
                adicionar("Tela", nomeBonito(it), "Automatico: tela declarada no pacote ($it).")
            }
        }

        servicos.take(30).forEach {
            adicionar("Funcao", nomeBonito(it), "Automatico: servico em segundo plano declarado no pacote ($it).")
        }
        recebedores.filter { it.contains("Widget", true) || it.contains("Alarm", true) || it.contains("Boot", true) }
            .take(20).forEach {
                val nome = if (it.contains("Widget", true)) "Widget na tela inicial" else nomeBonito(it)
                adicionar("Funcao", nome, "Automatico: recebedor declarado no pacote ($it).")
            }
        if (provedores.any { it.contains("FileProvider", true) }) {
            adicionar("Funcao", "Compartilhar arquivos", "Automatico: provedor de arquivos declarado no pacote.")
        }

        permissoes.forEach { permissao ->
            funcoesPorPermissao[permissao]?.let { (nome, detalhe) ->
                adicionar("Funcao", nome, "Automatico: permissao $permissao. $detalhe")
            }
        }
        if (p.estudo.contains("BILLING", true) || p.estudo.contains("billing", true)) {
            adicionar("Funcao", "Assinatura / compras", "Automatico: cobranca dentro do aplicativo detectada no pacote.")
        }
        if (p.estudo.contains("ads", true) || p.estudo.contains("AdMob", true)) {
            adicionar("Funcao", "Anuncios", "Automatico: rede de anuncios detectada no pacote. Na reconstrucao, decidir se entra.")
        }

        adicionar("Dado", "Conteudo principal", "Automatico: itens que o usuario cria e ve nas listas.")
        adicionar("Dado", "Ajustes", "Automatico: preferencias e configuracoes do usuario.")
        dadosPorFuncao.forEach { (funcao, dado) ->
            if (p.mapa.any { it.tipo == "Funcao" && it.nome == funcao }) {
                adicionar("Dado", dado, "Automatico: ligado a funcao $funcao.")
            }
        }
        if (p.estudo.contains("Backup permitido: sim")) {
            adicionar("Dado", "Backup", "Automatico: o alvo permite backup dos dados.")
        }
        return novos
    }

    // Um toque: mapa + plano prontos, sem IA.
    fun automatizar(p: Projeto): Int {
        val novos = gerarMapa(p)
        Plano.garantirComparacao(p)
        p.plano = Plano.gerar(p)
        return novos
    }
}

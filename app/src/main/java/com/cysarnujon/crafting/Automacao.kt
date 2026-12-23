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
            "settings", "config", "preferences" -> "Configurações"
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
        "CAMERA" to ("Camera" to "Fotografar, escanear código de barras ou OCR, conforme o uso no alvo."),
        "RECORD_AUDIO" to ("Microfone" to "Gravar audio ou ditado por voz."),
        "ACCESS_FINE_LOCATION" to ("Localização" to "Usar a posicao do aparelho."),
        "ACCESS_COARSE_LOCATION" to ("Localização aproximada" to "Usar a posicao aproximada do aparelho."),
        "POST_NOTIFICATIONS" to ("Notificações" to "Avisar o usuário fora do aplicativo."),
        "SCHEDULE_EXACT_ALARM" to ("Lembretes na hora certa" to "Agendar alarmes e lembretes exatos."),
        "USE_EXACT_ALARM" to ("Lembretes na hora certa" to "Agendar alarmes e lembretes exatos."),
        "RECEIVE_BOOT_COMPLETED" to ("Voltar ao ligar o aparelho" to "Reagendar lembretes e servicos depois de reiniciar."),
        "USE_BIOMETRIC" to ("Bloqueio com biometria" to "Proteger o aplicativo com digital ou rosto."),
        "USE_FINGERPRINT" to ("Bloqueio com digital" to "Proteger o aplicativo com a digital."),
        "READ_EXTERNAL_STORAGE" to ("Ler arquivos" to "Importar arquivos do aparelho."),
        "WRITE_EXTERNAL_STORAGE" to ("Salvar arquivos" to "Exportar arquivos para o aparelho."),
        "READ_MEDIA_IMAGES" to ("Fotos do aparelho" to "Escolher fotos da galeria."),
        "FOREGROUND_SERVICE" to ("Trabalho em segundo plano" to "Continuar rodando com notificação visível."),
        "WAKE_LOCK" to ("Manter acordado" to "Não deixar o aparelho dormir durante uma tarefa."),
        "VIBRATE" to ("Vibracao" to "Vibrar em avisos e toques."),
        "BLUETOOTH_CONNECT" to ("Bluetooth" to "Conectar em aparelhos Bluetooth."),
        "NFC" to ("NFC" to "Ler ou gravar etiquetas NFC."),
        "READ_CONTACTS" to ("Contatos" to "Ler os contatos do aparelho."),
        "CALL_PHONE" to ("Ligar" to "Fazer ligações pelo aplicativo."),
        "SEND_SMS" to ("SMS" to "Enviar mensagens SMS."),
        "BODY_SENSORS" to ("Sensores do corpo" to "Ler sensores de saude e movimento."),
        "ACTIVITY_RECOGNITION" to ("Reconhecer atividade" to "Detectar andar, correr e parar.")
    )

    private val dadosPorFuncao = listOf(
        "Camera" to "Fotos e arquivos gerados",
        "Notificações" to "Avisos agendados",
        "Lembretes na hora certa" to "Horarios dos lembretes",
        "Bloqueio com biometria" to "Ajuste de bloqueio",
        "Localização" to "Ultima posicao usada"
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
        val permissoes = secao(p.estudo, "Permissões")

        val flutter = p.estudo.contains("Tecnologia provavel: Flutter")
        if (flutter || atividades.size <= 1) {
            // App de tela unica nativa: as telas internas vem dos prints/captura.
            listOf(
                "Inicio" to "Tela principal (confirmar com print ou captura automática).",
                "Lista" to "Lista principal do conteúdo (confirmar com print ou captura automática).",
                "Detalhe" to "Detalhe de um item (confirmar com print ou captura automática).",
                "Adicionar / Editar" to "Formulário de criação e edição (confirmar com print ou captura automática).",
                "Busca" to "Buscar dentro do conteúdo (confirmar com print ou captura automática).",
                "Configurações" to "Ajustes do aplicativo (confirmar com print ou captura automática)."
            ).forEach { adicionar("Tela", it.first, "Automático: " + it.second) }
        } else {
            atividades.take(60).forEach {
                adicionar("Tela", nomeBonito(it), "Automático: tela declarada no pacote ($it).")
            }
        }

        servicos.take(30).forEach {
            adicionar("Função", nomeBonito(it), "Automático: serviço em segundo plano declarado no pacote ($it).")
        }
        recebedores.filter { it.contains("Widget", true) || it.contains("Alarm", true) || it.contains("Boot", true) }
            .take(20).forEach {
                val nome = if (it.contains("Widget", true)) "Widget na tela inicial" else nomeBonito(it)
                adicionar("Função", nome, "Automático: recebedor declarado no pacote ($it).")
            }
        if (provedores.any { it.contains("FileProvider", true) }) {
            adicionar("Função", "Compartilhar arquivos", "Automático: provedor de arquivos declarado no pacote.")
        }

        permissoes.forEach { permissao ->
            funcoesPorPermissao[permissao]?.let { (nome, detalhe) ->
                adicionar("Função", nome, "Automático: permissão $permissao. $detalhe")
            }
        }
        if (p.estudo.contains("BILLING", true) || p.estudo.contains("billing", true)) {
            adicionar("Função", "Assinatura / compras", "Automático: cobrança dentro do aplicativo detectada no pacote.")
        }
        if (p.estudo.contains("ads", true) || p.estudo.contains("AdMob", true)) {
            adicionar("Função", "Anuncios", "Automático: rede de anúncios detectada no pacote. Na reconstrução, decidir se entra.")
        }

        adicionar("Dado", "Conteúdo principal", "Automático: itens que o usuário cria e ve nas listas.")
        adicionar("Dado", "Ajustes", "Automático: preferências e configurações do usuário.")
        dadosPorFuncao.forEach { (funcao, dado) ->
            if (p.mapa.any { it.tipo == "Função" && it.nome == funcao }) {
                adicionar("Dado", dado, "Automático: ligado a função $funcao.")
            }
        }
        if (p.estudo.contains("Backup permitido: sim")) {
            adicionar("Dado", "Backup", "Automático: o alvo permite backup dos dados.")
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

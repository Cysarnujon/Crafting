package com.cysarnujon.crafting

object Plano {
    val etapasComparacao = listOf(
        "Nome, icone e cores próprios",
        "Todas as telas do mapa existem",
        "Menus e navegação iguais em função",
        "Cada função do mapa funciona",
        "Dados guardados e restaurados",
        "Sem internet continua util",
        "Permissões só as necessárias",
        "Backup e exportação funcionando",
        "Comparado tela por tela com prints",
        "Testado no aparelho"
    )

    fun gerar(p: Projeto): String {
        val telas = p.mapa.filter { it.tipo == "Tela" }
        val funcoes = p.mapa.filter { it.tipo == "Função" }
        val dados = p.mapa.filter { it.tipo == "Dado" }
        val sb = StringBuilder()
        sb.append("# Plano de reconstrução - ${p.nome}\n\n")
        sb.append("Alvo estudado por fora (clean-room): ${p.nome}")
        if (p.pacote.isNotBlank()) sb.append(" (${p.pacote})")
        if (p.versao.isNotBlank()) sb.append(", versão ${p.versao}")
        sb.append(".\nOrigem do estudo: ${p.origem.ifBlank { "nao informada" }}.\n")
        sb.append("Regra: nome, icone, cores e textos próprios. Nada de código ou conteúdo do original.\n\n")

        sb.append("## 1. Estudo da estrutura\n\n")
        sb.append(if (p.estudo.isBlank()) "Ainda sem estudo. Escolha o aplicativo instalado ou o APK/APKS.\n" else p.estudo + "\n")

        sb.append("\n## 2. Prints recebidos (${p.prints.size})\n\n")
        if (p.prints.isEmpty()) sb.append("- Nenhum print ainda. Mande as telas principais do alvo.\n")
        p.prints.forEachIndexed { i, print ->
            sb.append("- Print ${i + 1}")
            if (print.tela.isNotBlank()) sb.append(" - ${print.tela}")
            if (print.nota.isNotBlank()) sb.append(": ${print.nota}")
            sb.append("\n")
        }

        fun secao(titulo: String, itens: List<MapaItem>, vazio: String) {
            sb.append("\n## $titulo (${itens.size})\n\n")
            if (itens.isEmpty()) sb.append("- $vazio\n")
            itens.forEach {
                sb.append("- ${it.nome}")
                if (it.detalhe.isNotBlank()) sb.append(": ${it.detalhe}")
                sb.append("\n")
            }
        }
        secao("3. Telas mapeadas", telas, "Nenhuma tela mapeada ainda.")
        secao("4. Funções mapeadas", funcoes, "Nenhuma função mapeada ainda.")
        secao("5. Dados que guarda", dados, "Nenhum dado mapeado ainda.")

        sb.append("\n## 6. Modulos da reconstrução\n\n")
        sb.append("Código separado em partes, para crescer sem quebrar uma coisa ao mexer em outra:\n\n")
        sb.append("- Nucleo: navegação, tema e estado\n")
        if (telas.isNotEmpty()) telas.forEach { sb.append("- Tela ${it.nome}: ${it.detalhe.ifBlank { "reconstruir a partir do print" }}\n") }
        else sb.append("- Telas: uma por tela mapeada\n")
        if (funcoes.isNotEmpty()) sb.append("- Funções: ${funcoes.joinToString(", ") { it.nome }}\n")
        sb.append("- Dados: guardar local, backup e exportação\n")
        sb.append("- Ajustes: tema, permissões e sobre\n")

        sb.append("\n## 7. Ordem de construção\n\n")
        sb.append("1. Estrutura e navegação\n2. Telas com dados de exemplo\n3. Funções uma por uma\n")
        sb.append("4. Dados reais e backup\n5. Comparar com prints e corrigir\n6. Testar no aparelho\n")

        sb.append("\n## 8. Comparação\n\n")
        val itens = if (p.comparacao.isEmpty()) etapasComparacao.map { ComparacaoItem(it) } else p.comparacao
        itens.forEach { sb.append("- [${if (it.feito) "x" else " "}] ${it.nome}\n") }

        val faltando = mutableListOf<String>()
        if (p.estudo.isBlank()) faltando.add("estudo da estrutura")
        if (p.prints.isEmpty()) faltando.add("prints das telas")
        if (telas.isEmpty()) faltando.add("mapa de telas")
        if (funcoes.isEmpty()) faltando.add("mapa de funções")
        if (dados.isEmpty()) faltando.add("mapa de dados")
        sb.append("\n## 9. O que ainda falta\n\n")
        if (faltando.isEmpty()) sb.append("Mapeamento completo. Pronto para reconstruir.\n")
        else faltando.forEach { sb.append("- $it\n") }
        return sb.toString()
    }

    fun garantirComparacao(p: Projeto) {
        if (p.comparacao.isEmpty()) p.comparacao.addAll(etapasComparacao.map { ComparacaoItem(it) })
    }
}

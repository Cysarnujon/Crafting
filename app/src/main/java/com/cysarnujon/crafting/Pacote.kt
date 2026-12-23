package com.cysarnujon.crafting

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Pacote completo e organizado para enviar ao Ujon construir:
 * LEIA-ME, estudo, prints, mapa, plano, comparacao, dados e esqueleto.
 */
object Pacote {

    fun exportar(ctx: Context, p: Projeto): File {
        Construcao.gerarEsqueleto(ctx, p)
        val raiz = Repositorio.pastaCodigo(ctx, p)
        val destino = File(ctx.cacheDir, Construcao.slug(p.nome) + "-pacote-crafting.zip")

        fun ZipOutputStream.texto(caminho: String, conteudo: String) {
            putNextEntry(ZipEntry(caminho))
            write(conteudo.toByteArray(Charsets.UTF_8))
            closeEntry()
        }

        ZipOutputStream(destino.outputStream()).use { zip ->
            val leiaMe = StringBuilder()
            leiaMe.append("# Pacote Crafting - ").append(p.nome).append("\n\n")
            leiaMe.append("Ujon, este pacote saiu do Crafting (as 6 etapas: estudar, prints, mapa, plano, comparar e IA).\n")
            leiaMe.append("Construa a reconstrução clean-room de ").append(p.nome)
                .append(" a partir dele, com nome e visual próprios.\n")
            leiaMe.append("Nada de código, logo, nome, texto ou conteúdo do original.\n\n")
            leiaMe.append("## O que tem aqui\n")
            leiaMe.append("- 1-estudo/estrutura.md - estrutura publica do alvo\n")
            leiaMe.append("- 2-prints/ - prints das telas, com o nome de cada tela no arquivo\n")
            leiaMe.append("- 3-mapa/mapa.md e mapa.json - telas, funcoes e dados mapeados\n")
            leiaMe.append("- 4-plano/plano-de-reconstrucao.md - plano em modulos e ordem de construcao\n")
            leiaMe.append("- 5-comparar/comparacao.md - checklist de comparacao\n")
            leiaMe.append("- 6-projeto/ - esqueleto Android novo já gerado (módulos separados)\n")
            leiaMe.append("- projeto.json - dados completos do estudo\n\n")
            leiaMe.append("Alvo: ").append(p.nome)
            if (p.pacote.isNotBlank()) leiaMe.append(" (").append(p.pacote).append(")")
            if (p.versao.isNotBlank()) leiaMe.append(" ").append(p.versao)
            leiaMe.append("\nOrigem do estudo: ").append(p.origem.ifBlank { "não informada" })
            leiaMe.append("\nPrints: ").append(p.prints.size)
                .append(" - Itens no mapa: ").append(p.mapa.size).append("\n")
            zip.texto("LEIA-ME-para-o-Ujon.md", leiaMe.toString())

            zip.texto(
                "1-estudo/estrutura.md",
                "# Estudo da estrutura - " + p.nome + "\n\n" +
                    p.estudo.ifBlank { "Sem estudo de estrutura (estudo manual, por prints)." } + "\n"
            )

            val pastaPrints = Repositorio.pastaPrints(ctx, p)
            p.prints.forEachIndexed { i, print ->
                val arquivo = File(pastaPrints, print.arquivo)
                if (arquivo.exists()) {
                    val nomeTela = Construcao.slug(print.tela.ifBlank { "tela" })
                    val extensao = arquivo.extension.ifBlank { "img" }
                    zip.putNextEntry(ZipEntry("2-prints/%02d-%s.%s".format(i + 1, nomeTela, extensao)))
                    arquivo.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            val printsMd = StringBuilder("# Prints (" + p.prints.size + ")\n\n")
            p.prints.forEachIndexed { i, print ->
                printsMd.append("- Print ").append(i + 1)
                if (print.tela.isNotBlank()) printsMd.append(" - ").append(print.tela)
                if (print.nota.isNotBlank()) printsMd.append(": ").append(print.nota)
                printsMd.append("\n")
            }
            if (p.prints.isEmpty()) printsMd.append("Nenhum print ainda.\n")
            zip.texto("2-prints/prints.md", printsMd.toString())

            val mapaMd = StringBuilder()
            listOf("Tela" to "Telas", "Função" to "Funções", "Dado" to "Dados").forEach { (tipo, titulo) ->
                val itens = p.mapa.filter { it.tipo == tipo }
                mapaMd.append("# ").append(titulo).append(" (").append(itens.size).append(")\n\n")
                itens.forEach { item ->
                    mapaMd.append("- ").append(item.nome)
                    if (item.detalhe.isNotBlank()) mapaMd.append(": ").append(item.detalhe)
                    mapaMd.append("\n")
                }
                mapaMd.append("\n")
            }
            zip.texto("3-mapa/mapa.md", mapaMd.toString())
            zip.texto("3-mapa/mapa.json", JSONArray().also { a ->
                p.mapa.forEach {
                    a.put(JSONObject().put("tipo", it.tipo).put("nome", it.nome).put("detalhe", it.detalhe))
                }
            }.toString(2))

            zip.texto("4-plano/plano-de-reconstrucao.md", Plano.gerar(p))

            val comparacaoMd = StringBuilder("# Comparação\n\n")
            val itens = if (p.comparacao.isEmpty())
                Plano.etapasComparacao.map { ComparacaoItem(it) } else p.comparacao
            itens.forEach {
                comparacaoMd.append("- [").append(if (it.feito) "x" else " ")
                    .append("] ").append(it.nome).append("\n")
            }
            zip.texto("5-comparar/comparacao.md", comparacaoMd.toString())

            zip.texto("projeto.json", p.paraJson().toString(2))

            raiz.walkTopDown().filter { it.isFile }.forEach { arquivo ->
                zip.putNextEntry(
                    ZipEntry("6-projeto/" + arquivo.relativeTo(raiz).path.replace('\\', '/'))
                )
                arquivo.inputStream().use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
        Construcao.registrar(
            p,
            "Pacote completo para o Ujon exportado: " + destino.name +
                " (" + destino.length() + " bytes, " + p.prints.size + " prints)."
        )
        Repositorio.salvar(ctx, p)
        return destino
    }
}

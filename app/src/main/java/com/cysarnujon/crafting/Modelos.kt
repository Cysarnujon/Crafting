package com.cysarnujon.crafting

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

data class PrintItem(var arquivo: String, var tela: String = "", var nota: String = "")
data class MapaItem(var tipo: String, var nome: String, var detalhe: String = "")
data class ComparacaoItem(var nome: String, var feito: Boolean = false)

data class Projeto(
    var id: String,
    var nome: String,
    var origem: String = "",
    var pacote: String = "",
    var versao: String = "",
    var estudo: String = "",
    var plano: String = "",
    var prints: MutableList<PrintItem> = mutableListOf(),
    var mapa: MutableList<MapaItem> = mutableListOf(),
    var comparacao: MutableList<ComparacaoItem> = mutableListOf(),
    var nomeClone: String = "",
    var repoGithub: String = "",
    var registroConstrucao: String = "",
    var arquivosGerados: MutableList<String> = mutableListOf(),
    var criadoEm: Long = System.currentTimeMillis()
) {
    fun paraJson(): JSONObject {
        val o = JSONObject()
        o.put("id", id); o.put("nome", nome); o.put("origem", origem)
        o.put("pacote", pacote); o.put("versao", versao); o.put("estudo", estudo)
        o.put("plano", plano); o.put("criadoEm", criadoEm)
        o.put("nomeClone", nomeClone); o.put("repoGithub", repoGithub)
        o.put("registroConstrucao", registroConstrucao)
        o.put("arquivosGerados", JSONArray(arquivosGerados))
        o.put("prints", JSONArray().also { a -> prints.forEach { a.put(JSONObject().put("arquivo", it.arquivo).put("tela", it.tela).put("nota", it.nota)) } })
        o.put("mapa", JSONArray().also { a -> mapa.forEach { a.put(JSONObject().put("tipo", it.tipo).put("nome", it.nome).put("detalhe", it.detalhe)) } })
        o.put("comparacao", JSONArray().also { a -> comparacao.forEach { a.put(JSONObject().put("nome", it.nome).put("feito", it.feito)) } })
        return o
    }
    companion object {
        fun deJson(o: JSONObject): Projeto {
            val p = Projeto(o.optString("id"), o.optString("nome", "Sem nome"))
            p.origem = o.optString("origem"); p.pacote = o.optString("pacote")
            p.versao = o.optString("versao"); p.estudo = o.optString("estudo")
            p.plano = o.optString("plano"); p.nomeClone = o.optString("nomeClone")
            p.repoGithub = o.optString("repoGithub"); p.registroConstrucao = o.optString("registroConstrucao")
            o.optJSONArray("arquivosGerados")?.let { a -> for (i in 0 until a.length()) p.arquivosGerados.add(a.optString(i)) }
            p.criadoEm = o.optLong("criadoEm", System.currentTimeMillis())
            o.optJSONArray("prints")?.let { a -> for (i in 0 until a.length()) { val x = a.optJSONObject(i) ?: continue; p.prints.add(PrintItem(x.optString("arquivo"), x.optString("tela"), x.optString("nota"))) } }
            o.optJSONArray("mapa")?.let { a -> for (i in 0 until a.length()) { val x = a.optJSONObject(i) ?: continue; p.mapa.add(MapaItem(x.optString("tipo").replace("Funcao","Função"), x.optString("nome"), x.optString("detalhe"))) } }
            o.optJSONArray("comparacao")?.let { a -> for (i in 0 until a.length()) { val x = a.optJSONObject(i) ?: continue; p.comparacao.add(ComparacaoItem(x.optString("nome"), x.optBoolean("feito"))) } }
            return p
        }
    }
}

object Repositorio {
    private fun pasta(ctx: Context): File = File(ctx.filesDir, "projetos").apply { mkdirs() }
    fun pastaCodigo(ctx: Context, projeto: Projeto): File = File(pasta(ctx), projeto.id + "-codigo").apply { mkdirs() }
    fun pastaPrints(ctx: Context, projeto: Projeto): File = File(pasta(ctx), projeto.id + "-prints").apply { mkdirs() }
    fun listar(ctx: Context): MutableList<Projeto> {
        val lista = mutableListOf<Projeto>()
        pasta(ctx).listFiles { f -> f.extension == "json" }?.forEach { f ->
            runCatching { lista.add(Projeto.deJson(JSONObject(f.readText()))) }
        }
        return lista.sortedByDescending { it.criadoEm }.toMutableList()
    }
    fun salvar(ctx: Context, p: Projeto) {
        File(pasta(ctx), p.id + ".json").writeText(p.paraJson().toString(2))
    }
    fun apagar(ctx: Context, p: Projeto) {
        File(pasta(ctx), p.id + ".json").delete()
        pastaPrints(ctx, p).deleteRecursively()
        pastaCodigo(ctx, p).deleteRecursively()
    }
    fun novoId(): String = "p" + System.currentTimeMillis().toString(36)
}

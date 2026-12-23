# Crafting

Clonador clean-room do Fernando: engenharia reversa por fora de outro aplicativo para reconstruir uma versao propria do zero, com nome e visual proprios.

## Fluxo

1. Escolher um aplicativo instalado ou um arquivo APK/APKS.
2. Estudar a estrutura: pacote, versao, permissoes, componentes, recursos, arquiteturas e bibliotecas nativas.
3. Receber prints do aplicativo alvo e anotar o que cada tela mostra.
4. Mapear telas, menus, funcoes e dados.
5. Gerar o plano de reconstrucao em modulos.
6. Comparar a reconstrucao com o alvo, item por item, e corrigir.

## Regra clean-room

Nada de codigo, logo, nome, texto ou conteudo do aplicativo original. So comportamento observado, telas, funcoes e formatos publicos.

## IA opcional

Gemini ou NVIDIA, uma ativa por vez, chave guardada criptografada so no aparelho. Sem chave, o Crafting funciona inteiro no modo local.

## Versao

1.0 - primeiro estudo completo: estrutura, prints, mapa, plano, comparacao e IA opcional.

## 1.1 - automatico e atualizacao por dentro

- Mapa e plano nascem automaticos do estudo da estrutura (telas, funcoes e dados inferidos de componentes, permissoes e tecnologia), sem IA e sem chave.
- Captura automatica por acessibilidade: navegando no aplicativo alvo, cada tela vira print e textos visiveis guardados no aparelho; importar captura monta telas, funcoes, prints, mapa e plano sozinho.
- Importar prints de uma pasta inteira, com nome da tela e mapa automaticos.
- Atualizar o Crafting por dentro do app: verifica a ultima release no GitHub (silencioso uma vez por dia), baixa o APK com progresso e abre a instalacao por cima.

## 1.2 - pacote completo para o Ujon (Construir desativado)

- Decisao do Fernando: construir por IA dentro do Crafting fica desativado por enquanto, visivel na aba Construir.
- O Crafting faz as 6 etapas (estudar, prints, mapa, plano, comparar e IA de analise) e gera um pacote completo e organizado para enviar certinho para o Ujon construir.
- Pacote (zip) com pastas numeradas: LEIA-ME para o Ujon, 1-estudo, 2-prints (com nome de cada tela), 3-mapa (md e json), 4-plano, 5-comparar, 6-projeto (esqueleto Android novo em modulos) e projeto.json.
- Compartilhar direto da aba Construir, com texto pronto para a conversa com o Ujon.

## 1.3 - correção da IA NVIDIA e acentos

- Modelo NVIDIA antigo (fim de vida, erro 410) trocado por modelo atual, com modelos reserva da mesma IA se um sair do ar.
- Erros da IA em mensagem curta em português, sem JSON cru na tela.
- Acentos corrigidos nos textos do aplicativo.

## 1.4 - captura automática corrigida

- Causa do não funcionar: em aplicativo Flutter a árvore de acessibilidade vem quase vazia e a captura desistia antes do print. Agora o print sai mesmo sem textos.
- Captura ao trocar de janela e ao tocar, com descarte de tela repetida pelo conteúdo do print.
- Botão flutuante Capturar por cima do aplicativo alvo, com a contagem de telas; segurar abre o Crafting.
- Diagnóstico na aba Prints: acessibilidade ligada, serviço rodando, pacote alvo, último app visto, quantas capturas e último erro.
- Ao voltar para o Crafting, a captura importa sozinha para prints, mapa e plano. Sem passo manual escondido.

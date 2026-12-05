# CosmoPro 2.0 — projeto-fonte

## Compilação

Este projeto usa Paper API 26.3 e Java 25, seguindo as configurações do pacote anterior.

- Com Maven instalado: `mvn clean package`
- Pelo GitHub: envie todos os arquivos do projeto para um repositório e abra **Actions → Build CosmoPro → Run workflow**. O JAR será publicado em **Artifacts**.

## Comandos

- `/cosmo` — abre o menu visual das seis joias.
- `/cosmo ranking` — mostra o ranking salvo.
- `/cosmo pontos` — consulta seus pontos.
- `/cosmo dar <joia> <jogador>` — entrega uma joia sem dono (admin).
- `/cosmo transferir <joia> <jogador>` — transfere a propriedade de uma joia (admin).
- `/cosmo juggernaut iniciar|parar` — controla o evento (admin).
- `/cosmo titulo dar <jogador> <título>` — título manual (admin).
- `/cosmo titulo remover <jogador>` — remove título manual (admin).
- `/cosmo admin pontos <atividade> <valor>` — ajusta pontuação (admin).

## Observações

- Os pontos, estatísticas, títulos manuais e donos das joias são salvos em arquivos YAML.
- O ranking do TAB mostra posição e pontos de todos os jogadores online; o comando `/cosmo ranking` mostra os 10 melhores registrados.
- A Caçada Cósmica inicia automaticamente quando há pelo menos dois jogadores online. O alvo recebe 100 pontos a cada 10 minutos sobrevividos; quem o derrota recebe 200.
- O Juggernaut dura 20 minutos; após o primeiro início manual, os ciclos seguintes tentam iniciar automaticamente após 40 minutos, quando houver pelo menos dois jogadores online.
- O menu das joias é visual; se a joia verdadeira estiver guardada em um inventário carregado, o menu não cria outra cópia. O código procura inventários de jogadores e blocos em chunks carregados.
- Antes de instalar, faça backup do JAR e da pasta `plugins/CosmoPro` do servidor. Esta versão-fonte ainda precisa ser compilada e testada no servidor real.

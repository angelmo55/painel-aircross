# Painel Aircross 3.2

Painel automotivo em português do Brasil para centrais com Android 8.1 (API 27) ou posterior. O projeto usa Java e componentes nativos do Android.

## Painel principal

A tela inicial mostra o carro em destaque com o nome do modelo, o velocímetro lateral em km/h, o clima e cinco atalhos por ícone para Mapa, CarPlay, YouTube, Android Auto e Aplicativos. As demais leituras estão em Diagnóstico. O recorte de estúdio do Aircross foi gerado com o ImageGen a partir das duas referências, com o veículo voltado à esquerda e os faróis apagados para permitir a prévia. Os dois cenários de estúdio também foram gerados com ImageGen a partir das respectivas referências. O prompt pediu um palco vazio em metal escuro com linha de luz e piso elíptico, em azul e vermelho, sem carro, texto ou elementos da interface. Os três novos temas usam um segundo atlas com titânio escovado em âmbar, carbono em verde-esmeralda e metal facetado em violeta, com luz horizontal e piso elíptico. Os arquivos são aircross_estudio.webp, palco_azul.webp e palco_vermelho.webp em app/src/main/res/drawable-nodpi.

- Em **Configurações → Aparência → Tema do painel**, escolha **Azul elétrico**, com iluminação azul, **Vermelho esportivo**, com plataforma vermelha, além de **Âmbar GT**, **Esmeralda Carbono**, **Violeta Noturno** , **Gelo Alpino**, **Rubi Carbono**, **Titânio Pérola** e sete cores adicionais.
- Toque no símbolo do clima ao lado da temperatura para autorizar a consulta por localização aproximada. Depois, toque no cabeçalho para abrir a previsão de três dias. A consulta depende de localização e internet e utiliza o [Open-Meteo](https://open-meteo.com/en/docs).
- **CarPlay** e **Android Auto** abrem os receptores configurados na central. No primeiro toque, escolha o receptor instalado. Cada atalho pode apontar para o mesmo receptor ou para receptores diferentes. **Aplicativos** abre a gaveta nativa quando o launcher aceita a ação do Android. Em centrais que não expõem essa ação, o botão abre a tela inicial do launcher original. **YouTube** abre o app ou a página web.
- Em **Diagnóstico**, consulte o perfil Raise da central e a prévia dos faróis do Aircross. A detecção de sinais CAN requer uma interface de leitura acessível e validação na TS7. Veja [integração CAN](INTEGRACAO_CAN_LEIA.txt).
- **Diagnóstico** reúne os estados de faróis, portas, setas, ré, ignição e freio de mão, além das leituras do adaptador OBD2 opcional. As leituras dependem dos PIDs que o carro disponibiliza.

## Modelos e movimento

Em **Configurações → Aparência → Modelo do carro**, há 19 modelos identificados e três silhuetas genéricas. Os 12 novos recortes foram gerados com o ImageGen em uma única grade de veículos em vista dianteira de três quartos, com iluminação de estúdio, faróis apagados e fundo transparente. Os recortes WebP ficam em `app/src/main/res/drawable-nodpi`.

Em **Configurações → Ativar velocidade por GPS**, autorize a localização para usar a velocidade sem adaptador. Quando disponível, a leitura OBD2 tem prioridade. Os modelos com imagem usam essa velocidade para mover o centro dos aros, as faixas e a carroceria. No Aircross ilustrado, os faróis funcionam em horário fixo. A iluminação dos faróis do desenho usa exclusivamente a hora local do aparelho, liga às 18h e desliga às 6h. O cenário reage ao clima com animação atrás do carro. O movimento pode ser desativado e testado em **Configurações → Aparência → Prévia da animação**. A prévia usa velocidade simulada.

Os cenários Gelo Alpino, Rubi Carbono e Titânio Pérola foram gerados com ImageGen a partir de referências de cockpit da BMW e de iluminação ambiente da Mercedes-Benz. O atlas pediu três palcos escuros com metal, faixas de LED e anéis no piso em ciano, rubi e pérola, sem carro, ícones ou texto. Os três recortes ficam em app/src/main/res/drawable-nodpi.

Em **Configurações → Aparência → Tamanho do painel**, escolha Padrão, +30%, +50% ou +70%. A ampliação ajusta ícones e textos, com limites conforme o espaço disponível.

Em **Diagnóstico → OBD2 Bluetooth**, use **Buscar Bluetooth clássico** para localizar e parear o HHOBD. Ao tocar em Parear, a sequência configurada tenta 01234 e, se o Android aceitar o envio mas o pareamento falhar, tenta 0000 uma vez. Confirme o aviso do Android se a central exigir. Em seguida, selecione o adaptador em Adaptadores pareados se a conexão não abrir sozinha. Se o Car Scanner estiver configurado em Bluetooth LE, use **Buscar Bluetooth LE**. O Painel aceita os serviços seriais BLE FFF0, FFE0, 18F0 e Nordic UART. Desconecte o outro aplicativo do adaptador antes do teste.

Na **Prévia da animação** do Aircross, toque em **Abrir portas** para ver as duas portas visíveis abrirem com o carro parado. **Fechar portas** retoma a velocidade da prévia.

## Compilação

Use Android SDK 34, JDK 17 ou 21 e o Gradle Wrapper. No Windows, execute `gradlew.bat :app:assembleDebug`. O identificador principal é `br.com.garagemts7`. A opção `-PinstalacaoParalela` compila uma cópia de teste separada. O APK entregue é assinado para teste. Antes de distribuir comercialmente, configure assinatura de produção e um serviço de previsão que cubra o uso comercial. O endpoint público desta build destina-se a testes pessoais. Consulte os [planos do Open-Meteo](https://open-meteo.com/en/pricing).

Os ícones dos atalhos vêm da documentação da [Apple](https://support.apple.com/pt-br/guide/iphone/iph6860e6b53/ios), do [Google](https://partnermarketinghub.withgoogle.com/brands/android-auto/visual-identity/visual-identity/) e do [YouTube](https://developers.google.com/youtube/terms/branding-guidelines).

## Central Drive

Toque em **Configurações → Central multimídia** para abrir a **Central Drive**.

- **Mapa integrado:** disponível pelo primeiro ícone do painel, no espaço do carro, com os atalhos e o velocímetro visíveis. Mostra a posição via GPS, mapa online do OpenStreetMap, busca de endereços, locais próximos e rota OSRM com distância, duração estimada e lista de manobras em português. A partida pode ser o GPS ou um endereço escolhido em **Origem**. A busca aceita rua, número, bairro, cidade e CEP. Se a busca principal vier sem confirmação do número, o app pode consultar o geocodificador do Android. Resultados com número e CEP correspondentes têm prioridade. Os demais aparecem como ponto aproximado quando a consulta contém número. Use **Atualizar rota** para recalcular a partir da posição atual e **Voltar ao carro** para regressar ao painel. Requer conexão. Depois de traçar o percurso, toque em **Iniciar rota** para seguir o GPS com movimento suave e acompanhar as manobras conforme se aproxima delas. **Encerrar rota** volta à visão geral. A atualização do traçado é manual. O mapa requer conexão e as estimativas não incluem trânsito ao vivo.
- **Central multimídia:** arquivos locais selecionados no gerenciador, seis rádios SomaFM, um feed RSS de exemplo e entrada para outros feeds HTTPS. Inclui volume, seleção de faixa, pausa e progresso para arquivos com duração disponível. O botão **Player externo** mantém os atalhos e comandos de mídia anteriores.
- **Telefone:** marcador, seletor Android de contatos, número favorito, lista de números enviados ao marcador pela Garagem, compositor de SMS e ditado. O envio de mensagens e a confirmação de chamadas ficam no app correspondente. A Garagem não lê SMS, notificações ou o registro geral de chamadas.
- **Voz:** usa o reconhecedor Android quando instalado. Comandos em português para busca de destino, reprodução, pausa, próxima faixa e número favorito. O resumo de rota usa o sintetizador de voz disponível na central. A interface continua em português.
- **Tela externa:** painel adicional em uma tela que o Android exponha ao aplicativo. Vídeo direto e páginas HTTPS só ficam disponíveis com uma leitura estável de GPS e o carro parado. Perder o sinal ou detectar movimento encerra o vídeo ou a página; a tela passa ao painel. Não substitui o receptor de CarPlay, Android Auto ou Espelhamento do firmware.
- **Estado da central e brilho:** rede ativa, bateria da central, posição, precisão e rumo do GPS, além de brilho da janela com opção de voltar ao ajuste do sistema.

### Modelos e fundos da Garagem

Em **Configurações → Aparência → Modelo do carro**, o catálogo mantém o Aircross e inclui Volkswagen Gol, Fiat Uno Way, Chevrolet Onix, Hyundai HB20, Renault Duster e Toyota Corolla, cada um com um render ilustrativo recortado. A animação das rodas continua disponível para a imagem do Aircross.

Em **Configurações → Aparência → Fundo do painel**, escolha **Cidade synthwave**, **Sol retrô**, **Avenida neon** ou **Chuva noturna**. Os quatro fundos usam as imagens fornecidas, com movimento suave de camadas e efeitos de luz, partículas, rastros neon ou chuva. O controle **Movimento do fundo** deixa a cena parada.

## Conexão com o celular

CarPlay, Android Auto e espelhamento usam o receptor instalado na TS-7. A conexão por USB ou sem fio e a disponibilidade dos modos variam com o receptor e o firmware. Se o receptor abrir no próprio menu, selecione ali **CarPlay**, **Android Auto** ou **Espelhar**. O aplicativo não implementa um receptor de projeção próprio.

## Trajetos, combustível e diagnóstico

- Em **Viagem**, inicie uma gravação e depois finalize para salvá-la. Se você permitir as notificações do próprio Garagem, uma notificação permite abrir ou finalizar a gravação enquanto outro app está aberto. Se a central desligar, use **Retomar viagem** ou **Salvar trajeto interrompido**. O GPS precisa de permissão e sinal. A tela lista os últimos 20 trajetos.
- Em **Registrar tanque cheio**, informe o hodômetro, os litros adicionados e, se quiser, o total pago. Dois abastecimentos completos dão a média em km/L. O custo por quilômetro usa o total pago no segundo abastecimento. Abastecimentos parciais entre esses registros tornam esses cálculos imprecisos.
- Em **Diagnóstico**, conecte um adaptador ELM327 compatível por Bluetooth clássico SPP ou Wi-Fi. Para Bluetooth, pareie o adaptador nas configurações Android e selecione-o no painel. Para Wi‑Fi, conecte a central à rede do adaptador e informe o IPv4 e a porta do fabricante.
- O diagnóstico lê os parâmetros de motor e emissões que o veículo disponibiliza, incluindo RPM, temperatura e códigos de falha armazenados. A consulta é somente leitura. No painel, o consumo médio vem da sessão OBD2 quando há dados válidos. Na ausência dessa média, o painel mostra a média dos abastecimentos. O valor instantâneo exige velocidade e taxa de combustível informadas pelo OBD2.
- A Garagem mostra a distância da viagem GPS em andamento, ou a distância monitorada na sessão OBD2 quando não há gravação GPS. Um travessão indica dados indisponíveis. A sessão OBD2 encerra quando o app sai de tela. O registro GPS em andamento tem seu próprio serviço.
- A versão 1.2.0 usa o app de navegação instalado. Assistente de voz próprio, mapas offline próprios, gravação por câmera USB e alertas ADAS não estão incluídos.

## Android Studio

Abra esta pasta no Android Studio com JDK 17 e Android SDK 34. Use `./gradlew :app:assembleDebug` no Linux ou macOS, ou `gradlew.bat :app:assembleDebug` no Windows. O APK entregue foi assinado com uma chave própria do Garagem TS-7. O código-fonte não inclui a chave privada de assinatura. Para atualizar uma instalação existente, a nova versão deve usar o mesmo identificador e o mesmo certificado.




Em **Configurações → Aparência → Faróis pelo brilho**, salve os níveis de dia e de noite da central para sincronizar os faróis do desenho. A opção **Usar horário** restaura o acendimento das 18h às 6h.

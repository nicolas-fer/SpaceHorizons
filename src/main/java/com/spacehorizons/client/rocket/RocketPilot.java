package com.spacehorizons.client.rocket;

import com.spacehorizons.SpaceHorizons;
import com.spacehorizons.rocket.FlightMode;
import com.spacehorizons.rocket.RocketControlPayload;
import com.spacehorizons.rocket.RocketEntity;
import com.spacehorizons.ship.AnchorRequestPayload;

import net.minecraft.client.CameraType;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Input;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.MovementInputUpdateEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import org.jspecify.annotations.Nullable;

/**
 * O piloto no cliente: lê as teclas, mantém o acelerador e manda o {@link RocketControlPayload} ao servidor.
 *
 * <ul>
 *   <li>{@link MovementInputUpdateEvent}: guarda o {@code Input} do tick (W/S/A/D, Shift, Ctrl) e <b>mascara Shift e sprint</b>
 *       quando se pilota. Shift sobe o acelerador, e o vanilla desmontaria o jogador com ele; sem mascarar, o servidor também
 *       receberia Shift nos pacotes de entrada. A saída do foguete é a tecla G (pousado).</li>
 *   <li>{@link ClientTickEvent.Pre}: descarta os cliques das teclas do vanilla que dividem o código com as do foguete (Q solta
 *       item, E abre o inventário, T abre o chat), que o vanilla trataria logo em seguida.</li>
 *   <li>{@link ClientTickEvent.Post}: monta e envia o pacote (ao mudar e a cada 5 ticks; flags de borda uma vez por aperto).</li>
 * </ul>
 */
@EventBusSubscriber(modid = SpaceHorizons.MODID, value = Dist.CLIENT)
public final class RocketPilot {
    private static final RocketControlLink LINK = new RocketControlLink();
    /** Compara o acelerador comandado com o que o servidor aplicou (o painel avisa se o comando não foi aceito). */
    private static final ThrottleWatch WATCH = new ThrottleWatch();

    /** O {@code Input} do vanilla neste tick, antes da máscara (Shift/Ctrl viram acelerador, W/S/A/D viram giro). */
    private static Input held = Input.EMPTY;
    private static boolean wasPiloting;
    private static boolean helpShown;
    /** O foguete pilotado por último e o mundo dele: o mesmo foguete noutro mundo é o voo continuando depois de uma troca de dimensão, não um embarque. */
    private static java.util.@Nullable UUID lastRocket;
    private static net.minecraft.client.multiplayer.@Nullable ClientLevel lastRocketLevel;
    /** O tempo máximo de um quadro segurado na troca: passou disto, é melhor mostrar o mundo do que parecer travado. */
    private static final long ARRIVAL_HOLD_NANOS = 500_000_000L;
    private static long arrivalStart;
    private static @Nullable RocketControlPayload lastSent;
    /** O último pacote que levava alguma flag de borda (SAS, paraquedas, desmontar, cheio, corta); para o autoteste. */
    private static @Nullable RocketControlPayload lastFlagged;
    private static int sentCount;

    private RocketPilot() {
    }

    /** O foguete que o jogador local pilota (sentado no cockpit), ou null. */
    public static @Nullable RocketEntity rocket() {
        LocalPlayer player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof RocketEntity rocket && rocket.getControllingPassenger() == player ? rocket : null;
    }

    public static boolean isPiloting() {
        return rocket() != null;
    }

    /**
     * O foguete pilotado está chegando a outro mundo e ainda não apareceu (ou não está pronto) neste cliente? Nesses ticks o piloto não está sentado em nada,
     * mas o voo continua: quem reage ao fim da pilotagem (o voo rápido) deve esperar.
     */
    public static boolean arriving() {
        return lastRocket != null && Minecraft.getInstance().level != lastRocketLevel;
    }

    /**
     * O piloto trocou de dimensão e o foguete ainda não está pronto neste cliente (cerca de 70 ms)? Enquanto isso o desenho do mundo fica parado no último quadro.
     */
    public static boolean holdFrameForArrival() {
        Minecraft mc = Minecraft.getInstance();
        if (lastRocket == null || mc.level == lastRocketLevel) {
            return false;
        }
        long now = System.nanoTime();
        if (arrivalStart == 0L) {
            arrivalStart = now;
            if (System.getProperty("spacehorizons.autotest") != null) {
                com.spacehorizons.SpaceHorizons.LOGGER.info("[HOLD] segurando o quadro na troca para {}", mc.level == null ? "nenhum mundo" : mc.level.dimension().identifier());
            }
        }
        return now - arrivalStart < ARRIVAL_HOLD_NANOS;
    }

    /** O acelerador que o piloto comanda (0..1); o painel mostra este, que reage no mesmo tick. */
    public static float throttle() {
        return LINK.throttle();
    }

    /** O acelerador que o servidor aplicou (dado sincronizado do foguete que se pilota), ou o comandado se não se pilota. */
    public static float appliedThrottle() {
        RocketEntity rocket = rocket();
        return rocket != null ? rocket.throttle() : LINK.throttle();
    }

    /** O servidor não está aplicando o acelerador comandado há alguns ticks (o painel mostra os dois). */
    public static boolean throttleNotAccepted() {
        return WATCH.notAccepted();
    }

    /**
     * Só para o autoteste: esquece que estava pilotando e zera o acelerador guardado. Entre dois voos do roteiro o jogador troca de
     * foguete no mesmo tick (sem passar por "não pilotando"), e o acelerador do voo anterior (0,84 no meio de uma frenagem) seguia sendo
     * mandado ao foguete novo, que decolava sozinho antes da partida.
     */
    public static void forgetPilotingForTest() {
        wasPiloting = false;
        LINK.reset(0.0F);
        WATCH.reset();
    }

    /** O último pacote enviado ao servidor (para o autoteste conferir), ou null. */
    public static @Nullable RocketControlPayload lastSent() {
        return lastSent;
    }

    /** O último pacote enviado com flag de borda, ou null (para o autoteste). */
    public static @Nullable RocketControlPayload lastFlagged() {
        return lastFlagged;
    }

    /** Quantos pacotes de controle já saíram nesta sessão (para o autoteste). */
    public static int sentCount() {
        return sentCount;
    }

    @SubscribeEvent
    static void onMovementInput(MovementInputUpdateEvent event) {
        if (event.getEntity() != Minecraft.getInstance().player || !isPiloting()) {
            return;
        }
        Input in = event.getInput().keyPresses;
        held = in;
        // sem Shift (desmontaria) e sem sprint: o vanilla e o servidor não os veem
        event.getInput().keyPresses = new Input(in.forward(), in.backward(), in.left(), in.right(), in.jump(), false, false);
    }

    @SubscribeEvent
    static void onClientTickPre(ClientTickEvent.Pre event) {
        if (isPiloting()) {
            discardVanillaClicksOnRocketKeys(Minecraft.getInstance());
        }
    }

    @SubscribeEvent
    static void onClientTickPost(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        RocketEntity rocket = rocket();
        if (rocket == null) {
            wasPiloting = false;
            held = Input.EMPTY;
            WATCH.reset();
            // desceu no mesmo mundo, ou a chegada passou do prazo sem foguete: a próxima troca de dimensão não é um voo continuando
            if (mc.level == lastRocketLevel || arrivalStart != 0L && System.nanoTime() - arrivalStart >= ARRIVAL_HOLD_NANOS) {
                lastRocket = null;
                arrivalStart = 0L;
            }
            return;
        }
        LocalPlayer player = mc.player;
        if (!wasPiloting) {
            wasPiloting = true;
            onBoard(mc, player, rocket, rocket.getUUID().equals(lastRocket) && mc.level != lastRocketLevel);
        }
        lastRocket = rocket.getUUID();
        // no espaço, o foguete só está pronto com a posição real do voo, que chega depois da entidade
        if (!com.spacehorizons.space.SpaceDimension.is(mc.level) || rocket.isVirtual()) {
            arrivalStart = 0L;
            lastRocketLevel = mc.level;
        }
        boolean screenOpen = mc.gui.screen() != null;
        if (!screenOpen && consumeClick(RocketKeys.CAMERA)) {
            toggleCamera(mc, player);
        }
        if (!screenOpen && consumeClick(RocketKeys.ANCHOR)) {
            // o servidor confere tudo (gerador, parada, espaço livre) e responde com o estado e os blocos que impedem
            ClientPacketDistributor.sendToServer(new AnchorRequestPayload());
        }
        RocketControlLink.Keys keys = screenOpen ? RocketControlLink.Keys.NONE : sampleKeys(mc, rocket);
        RocketControlPayload payload = LINK.tick(keys);
        if (payload != null) {
            lastSent = payload;
            if (payload.flags() != 0) {
                lastFlagged = payload;
            }
            sentCount++;
            ClientPacketDistributor.sendToServer(payload);
        }
        WATCH.tick(LINK.throttle(), rocket.throttle());
    }

    @SubscribeEvent
    static void onLoggingOut(ClientPlayerNetworkEvent.LoggingOut event) {
        wasPiloting = false;
        held = Input.EMPTY;
        lastSent = null;
    }

    // ---------------------------------------------------------------- entrada

    private static RocketControlLink.Keys sampleKeys(Minecraft mc, RocketEntity rocket) {
        boolean disassemble = consumeClick(RocketKeys.DISASSEMBLE);
        if (disassemble && rocket.flightMode() != FlightMode.LANDED) {
            // só pousado: avisa em vez de mandar um pedido que o servidor recusaria
            mc.player.sendOverlayMessage(Component.translatable("message.spacehorizons.rocket.not_landed"));
            disassemble = false;
        }
        boolean stage = consumeClick(RocketKeys.STAGE);
        if (stage && rocket.flightMode() == FlightMode.LANDED) {
            mc.player.sendOverlayMessage(Component.translatable("message.spacehorizons.rocket.stage_landed"));
            stage = false;
        }
        return new RocketControlLink.Keys(held.forward(), held.backward(), held.left(), held.right(), RocketKeys.ROLL_LEFT.isDown(),
                RocketKeys.ROLL_RIGHT.isDown(), held.shift(), held.sprint(), consumeClick(RocketKeys.FULL_THROTTLE),
                consumeClick(RocketKeys.CUT_THROTTLE), consumeClick(RocketKeys.NEXT_SAS), consumeClick(RocketKeys.PARACHUTE), disassemble,
                consumeClick(RocketKeys.NEXT_DESTINATION), stage);
    }

    /** Esvazia a fila de cliques da tecla e diz se houve algum. */
    private static boolean consumeClick(KeyMapping key) {
        boolean any = false;
        while (key.consumeClick()) {
            any = true;
        }
        return any;
    }

    /** Joga fora os cliques das teclas do vanilla que usam o mesmo código de alguma tecla do foguete. */
    private static void discardVanillaClicksOnRocketKeys(Minecraft mc) {
        for (KeyMapping vanilla : mc.options.keyMappings) {
            if (RocketKeys.ALL.contains(vanilla)) {
                continue;
            }
            for (KeyMapping rocketKey : RocketKeys.ALL) {
                if (vanilla.getKey().equals(rocketKey.getKey())) {
                    while (vanilla.consumeClick()) {
                        // descartado
                    }
                    break;
                }
            }
        }
    }

    // ---------------------------------------------------------------- embarque e câmera

    /**
     * Primeiro tick pilotando: acelerador no valor do foguete, cockpit em primeira pessoa, olhar livre zerado e a ajuda (uma vez). Numa troca de dimensão ({@code continuing}) o voo segue: a câmera que o jogador
     * escolheu e a tela ficam como estavam.
     */
    private static void onBoard(Minecraft mc, LocalPlayer player, RocketEntity rocket, boolean continuing) {
        LINK.reset(rocket.throttle());
        WATCH.reset();
        for (KeyMapping key : RocketKeys.ALL) {
            consumeClick(key);
        }
        resetLook(player);
        if (continuing) {
            return;
        }
        mc.options.setCameraType(CameraType.FIRST_PERSON);
        // troca o "Aperte Shift para desmontar" do vanilla, que aqui seria falso
        player.sendOverlayMessage(Component.translatable("message.spacehorizons.rocket.board_hint", RocketKeys.DISASSEMBLE.getTranslatedKeyMessage(),
                RocketKeys.CAMERA.getTranslatedKeyMessage()));
        if (!helpShown) {
            helpShown = true;
            player.sendSystemMessage(helpMessage(mc));
        }
    }

    private static void toggleCamera(Minecraft mc, LocalPlayer player) {
        mc.options.setCameraType(mc.options.getCameraType().isFirstPerson() ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        resetLook(player);
    }

    /** O olhar livre é o yaw/pitch do próprio jogador (o mouse já os mexe): zero = olhando para a frente da base da câmera. */
    static void resetLook(LocalPlayer player) {
        player.setYRot(0.0F);
        player.setXRot(0.0F);
        player.yRotO = 0.0F;
        player.xRotO = 0.0F;
    }

    /** O texto curto de ajuda com as teclas atuais (respeita as trocas feitas na tela de controles). */
    static Component helpMessage(Minecraft mc) {
        return Component.translatable("message.spacehorizons.rocket.help", mc.options.keyUp.getTranslatedKeyMessage(),
                mc.options.keyDown.getTranslatedKeyMessage(), mc.options.keyLeft.getTranslatedKeyMessage(),
                mc.options.keyRight.getTranslatedKeyMessage(), RocketKeys.ROLL_LEFT.getTranslatedKeyMessage(),
                RocketKeys.ROLL_RIGHT.getTranslatedKeyMessage(), mc.options.keyShift.getTranslatedKeyMessage(),
                mc.options.keySprint.getTranslatedKeyMessage(), RocketKeys.FULL_THROTTLE.getTranslatedKeyMessage(),
                RocketKeys.CUT_THROTTLE.getTranslatedKeyMessage(), RocketKeys.NEXT_SAS.getTranslatedKeyMessage(),
                RocketKeys.PARACHUTE.getTranslatedKeyMessage(), RocketKeys.DISASSEMBLE.getTranslatedKeyMessage(),
                RocketKeys.CAMERA.getTranslatedKeyMessage());
    }
}

package com.spacehorizons.rocket;

import org.joml.Quaterniond;
import org.jspecify.annotations.Nullable;

import com.spacehorizons.rocket.FlightMachine.Snapshot;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.AttitudeMath;
import com.spacehorizons.space.flight.AttitudeMath.SasMode;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.V3;

import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * Estado de voo e controle do foguete no servidor: o último comando do piloto (com detecção de borda dos bits de ação), o
 * instantâneo da {@link FlightMachine} (a verdade do voo), o portão de chunks e os contadores da travessia de dimensão. A
 * física em si é da {@link FlightMachine}; o encaixe com o mundo (tickets, troca de dimensão, pouso, telemetria) é do
 * {@link RocketFlightController}. É salvo junto com a entidade, porque a troca de dimensão a recria a partir do NBT.
 */
public final class RocketFlight {
    /** Ticks sem pacote depois dos quais o comando do piloto é tratado como neutro (rede ruim, alt-tab). */
    public static final int CONTROL_TIMEOUT_TICKS = 10;
    /** Depois de tantos ticks esperando o piloto rastrear o foguete (travessia), a simulação segue mesmo assim. */
    static final int MAX_ARRIVAL_TICKS = 100;
    /** Ticks sem piloto a bordo depois dos quais o comando (e o acelerador) é descartado. */
    static final int PILOT_GRACE_TICKS = 20;

    private FlightMode mode = FlightMode.LANDED;
    private RocketControlPayload control = RocketControlPayload.NEUTRAL;
    private long controlTick = Long.MIN_VALUE / 2;
    private int controlPackets;
    private int noPilotTicks;
    /** Autoteste: conta como piloto presente (uma nave só com tripulantes a pé, sem ninguém sentado, segue obedecendo ao comando do teste). */
    private boolean devtestPilot;
    /** Bits de ação que subiram (estavam apagados no pacote anterior) desde o último tick. */
    private int edges;

    @Nullable Snapshot snapshot;
    final ChunkGate gate = new ChunkGate();
    /** Pedidos do corredor de chunks à frente, na dimensão do corpo onde o foguete anda, e na do corpo abaixo (pré-carga da entrada). */
    final ChunkGate.Requester ahead = new ChunkGate.Requester();
    final ChunkGate.Requester below = new ChunkGate.Requester();
    /** No espaço: a posição REAL do foguete (coordenadas da dimensão de espaço); a entidade fica estacionada ({@link SpaceParking}). */
    @Nullable Vec3 spacePos;
    /** Pré-carga do local de pouso previsto (tickets do trecho final da descida, ver {@link LandingPreloadDriver}). */
    final LandingPreloader landing = new LandingPreloader();
    /** Level em que a pré-carga pediu tickets (para soltá-los no mesmo level) e contador de ticks dela. */
    net.minecraft.server.level.@Nullable ServerLevel landingLevel;
    int landingTicks;
    /** Recém-chegado de outra dimensão (ou carregado do disco em voo): espera o piloto estar pronto antes de simular. */
    boolean arrivalPending;
    int arrivalTicks;
    /** Velocidade das coordenadas (blocos/tick) do último passo: para pedir os chunks à frente mesmo com o passo segurado. */
    Vec3 lastVelocity = Vec3.ZERO;
    double lastClock = Double.NaN;
    /** O relógio do céu em que o estado deste tick do servidor vale (relógio do começo do passo mais a taxa); NaN antes do primeiro passo. */
    double poseClock = Double.NaN;
    /** Ticks segurados seguidos no tick anterior (só para registrar o fim de uma espera). */
    int lastHeld;
    boolean warnedNoSpace;
    /** A nave já pediu a conversão para o estaleiro na altitude de saída (fase 2a-ii): pede uma vez só. */
    boolean yardRequested;
    boolean warnedChunks;

    /**
     * Só dev (autoteste "jump"): põe o foguete em voo no espaço aberto no ponto e na velocidade dadas, em coordenadas da dimensão
     * de espaço (velocidade ABSOLUTA em E, blocos/tick), sem acelerar nem decolar. Chamada a cada tick antes do passo, mantém
     * a velocidade constante (a gravidade do passo anterior é descartada), para medir a dessincronia do cliente em voo rápido
     * sem depender da órbita real. {@code local} é a posição REAL (a entidade fica estacionada, ver {@link #spacePosition}). Mantém a atitude e o combustível do instantâneo atual.
     */
    public void devtestSetSpaceState(FrameBridge.Local local, double clock, double rate) {
        this.devtestSetSpaceState(local, clock, rate, SasMode.OFF);
    }

    /**
     * Só dev (autoteste {@code jupitermoon}): põe o foguete em voo no espaço aberto com o estado relativo a {@code body} (o corpo dominante, por
     * exemplo Júpiter) dado em coordenadas da dimensão de espaço, com {@code fuelMb} de combustível; a atitude do voo anterior fica.
     */
    public void devtestSetSpaceStateIn(SolarSystem.Body body, FrameBridge.Local local, double clock, double rate, double fuelMb) {
        Snapshot old = this.snapshot;
        Quaterniond attitude = old == null ? new Quaterniond() : old.attitude();
        FlightState state = FrameBridge.fromSpaceDimension(body, clock, rate, local, fuelMb);
        this.snapshot = new Snapshot(FlightMode.FLIGHT, state, attitude, V3.ZERO, SasMode.OFF, 0.0, false, null, fuelMb);
        this.spacePos = new Vec3(local.x(), local.y(), local.z());
    }

    /** O mesmo, com o modo do SAS dado (o piloto sentado em voo com o SAS ligado, autoteste {@code pilotsky}). */
    public void devtestSetSpaceState(FrameBridge.Local local, double clock, double rate, SasMode sas) {
        Snapshot old = this.snapshot;
        double fuel = old == null ? 0.0 : old.fuelMb();
        Quaterniond attitude = old == null ? new Quaterniond() : old.attitude();
        FlightState state = FrameBridge.fromSpaceDimension(SolarSystem.EARTH, clock, rate, local, fuel);
        this.snapshot = new Snapshot(FlightMode.FLIGHT, state, attitude, V3.ZERO, sas, 0.0, false, null, fuel);
        this.spacePos = new Vec3(local.x(), local.y(), local.z());
    }

    /**
     * Só dev (autoteste "jump", variante na Terra): põe o foguete em voo na dimensão da Terra no ponto e na velocidade dadas (em
     * coordenadas da dimensão, velocidade ao chão em blocos/tick), de pé, sem acelerar. Chamada a cada tick antes do passo, mantém a
     * velocidade (o arrasto e a gravidade do passo anterior são descartados), para medir o portão de chunks e a sincronia do cliente
     * a velocidade constante sobre o terreno de verdade.
     */
    public void devtestSetEarthState(FrameBridge.Local local, double clock, double rate) {
        devtestSetBodyState(SolarSystem.EARTH, local, clock, rate);
    }

    /** O mesmo de {@link #devtestSetEarthState} para a dimensão de qualquer corpo (o autoteste do cubo-esfera voa na dimensão de teste). */
    public void devtestSetBodyState(SolarSystem.Body body, FrameBridge.Local local, double clock, double rate) {
        devtestSetBodyState(body, local, clock, rate, false);
    }

    /** Idem; com {@code keepAttitude} a atitude inercial do voo anterior fica (só a posição e a velocidade são repostas). */
    public void devtestSetBodyState(SolarSystem.Body body, FrameBridge.Local local, double clock, double rate, boolean keepAttitude) {
        Snapshot old = this.snapshot;
        double fuel = old == null ? 0.0 : old.fuelMb();
        FlightState state = FrameBridge.fromDimension(body, clock, rate, local, fuel);
        Quaterniond upright = keepAttitude && old != null && old.flying()
                ? new Quaterniond(old.attitude())
                : AttitudeMath.localToInertial(body, clock, local.x(), local.z(), new Quaterniond());
        this.snapshot = new Snapshot(FlightMode.FLIGHT, state, upright, V3.ZERO, SasMode.OFF, 0.0, false, body, fuel);
    }

    /** O relógio do céu do tick atual do voo (o que a atitude e a posição sincronizadas valem); NaN se o voo ainda não andou. */
    public double poseClock() {
        return this.poseClock;
    }

    /** No espaço aberto, a posição real do foguete (coordenadas da dimensão de espaço, as mesmas de antes do estacionamento); null fora dele. */
    public @Nullable Vec3 spacePosition() {
        return this.spacePos;
    }

    /** A pré-carga do local de pouso (estado e progresso para a telemetria e o autoteste). */
    public LandingPreloader landing() {
        return this.landing;
    }

    public FlightMode mode() {
        return this.snapshot != null ? this.snapshot.mode() : this.mode;
    }

    /** O instantâneo do voo (null antes do primeiro tick do servidor). Só leitura: o estado é da máquina. */
    public @Nullable Snapshot snapshot() {
        return this.snapshot;
    }

    /** Põe o instantâneo do voo de uma entidade recém-criada (a descida da nave, fase 2b): o voo segue dele no próximo tick. */
    public void setSnapshot(Snapshot snapshot) {
        this.snapshot = snapshot;
    }

    /** Guarda o comando (já saneado) recebido no tick {@code tick}; os bits de ação que subiram viram bordas. */
    public void applyControl(RocketControlPayload payload, long tick) {
        RocketControlPayload clean = payload.sanitized();
        this.edges |= clean.flags() & ~this.control.flags();
        this.control = clean;
        this.controlTick = tick;
        this.controlPackets++;
    }

    /** O tick do último comando recebido (diagnóstico). */
    public long lastControlTick() {
        return this.controlTick;
    }

    /** Quantos comandos o piloto mandou a este foguete (diagnóstico). */
    public int controlPackets() {
        return this.controlPackets;
    }

    /**
     * O comando em vigor no tick {@code tick}: o último recebido. Faz mais de {@link #CONTROL_TIMEOUT_TICKS} ticks sem pacote (rede
     * ruim, cliente lento, alt-tab), os giros e os bits de ação voltam ao neutro (o "manche" solto), mas o ACELERADOR fica onde o
     * piloto o deixou: ele é uma alavanca, não um manche. Zerá-lo travava o motor de um piloto com o cliente a poucos ticks por segundo
     * (o batimento de 5 ticks do cliente passava do tempo limite) enquanto o painel dele seguia mostrando o acelerador comandado.
     * Sem piloto a bordo, o comando é descartado por {@link #trackPilot}.
     */
    public RocketControlPayload control(long tick) {
        if (tick - this.controlTick <= CONTROL_TIMEOUT_TICKS) {
            return this.control;
        }
        return this.control.throttle() > 0.0F ? new RocketControlPayload(0.0F, 0.0F, 0.0F, this.control.throttle(), (byte) 0)
                : RocketControlPayload.NEUTRAL;
    }

    /**
     * Chamado a cada tick do servidor: com o piloto a bordo zera a contagem; sem ele por mais de {@link #PILOT_GRACE_TICKS} ticks
     * (saiu, desconectou, o foguete carregou sem ninguém) o comando é descartado e o acelerador volta a zero. A tolerância cobre os
     * poucos ticks sem passageiro da troca de dimensão.
     */
    void trackPilot(boolean present) {
        if (present || this.devtestPilot) {
            this.noPilotTicks = 0;
        } else if (++this.noPilotTicks > PILOT_GRACE_TICKS) {
            this.control = RocketControlPayload.NEUTRAL;
        }
    }

    void setDevtestPilot(boolean on) {
        this.devtestPilot = on;
    }

    /** Os bits de ação que subiram desde a última chamada (e os zera). */
    int takeEdges() {
        int taken = this.edges;
        this.edges = 0;
        return taken;
    }

    /**
     * Devolve bordas de ação que um tick segurado (espera de chunks ou do piloto na travessia) não aplicou: sem isto o pulso
     * do SAS, que dura um pacote só, se perdia quando o passo era segurado.
     */
    void restoreEdges(int taken) {
        this.edges |= taken;
    }

    /** Um tick de simulação do servidor. */
    public void tick(RocketEntity rocket) {
        RocketFlightController.tick(rocket, this);
    }

    /** Só vale antes de haver instantâneo (carga do NBT); depois o modo é o da máquina. */
    public void setMode(FlightMode mode) {
        this.mode = mode;
    }

    // ---------------------------------------------------------------- NBT

    /** Grava o voo (só em voo: pousado, o estado é o da entidade). */
    void save(ValueOutput output) {
        Snapshot s = this.snapshot;
        if (s == null || !s.flying() || s.state() == null) {
            return;
        }
        ValueOutput out = output.child("Flight");
        out.putString("Zone", s.zoneBody() == null ? "space" : s.zoneBody().planet().id().getPath());
        out.putByte("Mode", s.mode().id());
        FlightState st = s.state();
        out.putString("Body", st.body().planet().id().getPath());
        putVec(out, "R", st.r());
        putVec(out, "V", st.v());
        out.putDouble("Fuel", st.fuelMb());
        // Tier 2: os outros combustíveis em chaves próprias (o químico continua em "Fuel": saves antigos e novos se leem dos dois lados)
        for (com.spacehorizons.space.flight.Propellant p : com.spacehorizons.space.flight.Propellant.values()) {
            if (p != com.spacehorizons.space.flight.Propellant.CHEMICAL && st.fuel().get(p) > 0.0) {
                out.putDouble("Fuel_" + p.key(), st.fuel().get(p));
            }
        }
        out.putDouble("Heat", st.heat());
        out.putDouble("Chute", st.chute());
        if (s.zoneBody() == null && this.spacePos != null) {
            // a posição real no espaço (a entidade fica estacionada) atravessa a recriação da entidade na troca de dimensão
            out.putDouble("SpaceX", this.spacePos.x);
            out.putDouble("SpaceY", this.spacePos.y);
            out.putDouble("SpaceZ", this.spacePos.z);
        }
        Quaterniond q = s.attitude();
        out.putDouble("Qx", q.x);
        out.putDouble("Qy", q.y);
        out.putDouble("Qz", q.z);
        out.putDouble("Qw", q.w);
        putVec(out, "Spin", s.spin());
        out.putByte("Sas", (byte) s.sas().ordinal());
        out.putDouble("Throttle", s.throttle());
        out.putBoolean("ChuteWanted", s.chuteRequested());
    }

    /** Lê o voo salvo por {@link #save}; sem o grupo (ou com corpo desconhecido) o foguete volta pousado. */
    void load(ValueInput input) {
        this.snapshot = null;
        input.child("Flight").ifPresent(in -> {
            SolarSystem.Body body = bodyByName(in.getStringOr("Body", ""));
            String zoneName = in.getStringOr("Zone", "space");
            SolarSystem.Body zone = "space".equals(zoneName) ? null : bodyByName(zoneName);
            if (body == null || (zone == null && !"space".equals(zoneName))) {
                return;
            }
            com.spacehorizons.space.flight.FuelLoad fuel = com.spacehorizons.space.flight.FuelLoad.chemical(in.getDoubleOr("Fuel", 0.0));
            for (com.spacehorizons.space.flight.Propellant p : com.spacehorizons.space.flight.Propellant.values()) {
                if (p != com.spacehorizons.space.flight.Propellant.CHEMICAL) {
                    fuel = fuel.with(p, in.getDoubleOr("Fuel_" + p.key(), 0.0));
                }
            }
            FlightState state = new FlightState(body, getVec(in, "R"), getVec(in, "V"), fuel, in.getDoubleOr("Heat", 0.0),
                    in.getDoubleOr("Chute", 0.0));
            Quaterniond q = new Quaterniond(in.getDoubleOr("Qx", 0.0), in.getDoubleOr("Qy", 0.0), in.getDoubleOr("Qz", 0.0),
                    in.getDoubleOr("Qw", 1.0)).normalize();
            FlightMode loaded = FlightMode.byId(in.getByteOr("Mode", FlightMode.FLIGHT.id()));
            if (loaded == FlightMode.LANDED) {
                loaded = FlightMode.FLIGHT;
            }
            this.snapshot = new Snapshot(loaded, state, q, getVec(in, "Spin"), SasMode.byId(in.getByteOr("Sas", (byte) 0)),
                    in.getDoubleOr("Throttle", 0.0), in.getBooleanOr("ChuteWanted", false), zone, state.fuelMb());
            // o acelerador atravessa a troca de dimensão (a entidade é recriada): vale até o primeiro pacote do piloto
            this.control = new RocketControlPayload(0.0F, 0.0F, 0.0F, (float) Math.max(0.0, Math.min(1.0, in.getDoubleOr("Throttle", 0.0))), (byte) 0);
            double spaceY = in.getDoubleOr("SpaceY", Double.NaN);
            this.spacePos = zone == null && !Double.isNaN(spaceY) ? new Vec3(in.getDoubleOr("SpaceX", 0.0), spaceY, in.getDoubleOr("SpaceZ", 0.0)) : null;
            this.arrivalPending = true;
            this.arrivalTicks = 0;
        });
    }

    private static void putVec(ValueOutput out, String key, V3 v) {
        out.putDouble(key + "x", v.x());
        out.putDouble(key + "y", v.y());
        out.putDouble(key + "z", v.z());
    }

    private static V3 getVec(ValueInput in, String key) {
        return new V3(in.getDoubleOr(key + "x", 0.0), in.getDoubleOr(key + "y", 0.0), in.getDoubleOr(key + "z", 0.0));
    }

    /** O corpo pelo nome do caminho do id do planeta ({@code earth}, {@code moon}, {@code mars}, {@code sun}); null se desconhecido. */
    static SolarSystem.@Nullable Body bodyByName(String name) {
        // SKY_BODIES: inclui Júpiter (órbita dele sem dimensão); com BODIES o voo salvo em órbita de Júpiter voltava pousado ao trocar de dimensão
        for (SolarSystem.Body body : SolarSystem.SKY_BODIES) {
            if (body.planet().id().getPath().equals(name)) {
                return body;
            }
        }
        return SolarSystem.SUN.planet().id().getPath().equals(name) ? SolarSystem.SUN : null;
    }
}

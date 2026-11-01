package com.spacehorizons.ship.eva;

import java.util.List;

import org.joml.Quaterniond;
import org.joml.Quaterniondc;

import com.spacehorizons.ship.ShipFlight;
import com.spacehorizons.ship.ShipFlightTicker;
import com.spacehorizons.space.SolarSystem;
import com.spacehorizons.space.flight.AttitudeMath;
import com.spacehorizons.space.flight.BodyPhysics;
import com.spacehorizons.space.flight.FlightState;
import com.spacehorizons.space.flight.FrameBridge;
import com.spacehorizons.space.flight.Kepler;
import com.spacehorizons.space.flight.V3;

import io.netty.buffer.ByteBuf;

/**
 * O jogador livre ligado à nave (fase 2c): o estado da EVA quando o jogador está no espaço a menos de {@link EvaZones#FREE_RADIUS} do
 * centro de uma nave que voa. Ali a posição e a velocidade são RELATIVAS à nave, nos eixos do estaleiro ({@code rel}, {@code relVel}); o
 * mundo absoluto é só a conta de {@link Frame#at}: a pose da nave mais a atitude vezes {@code rel}, na dimensão de espaço.
 *
 * <p>Isso acaba com o vai e volta na fronteira: o jogador sem jato acompanha a nave na curva da órbita e na rotação da dimensão, em vez
 * de andar em linha reta no referencial da dimensão. A conta de {@link Frame#at} e a de {@link Frame#relative} são as mesmas da correia
 * ({@link EvaTransfers}), então ida e volta são inversas exatas.
 *
 * <p>Ligado, a posição da ENTIDADE do jogador não anda com a nave: a nave anda dezenas de blocos por tick na dimensão de espaço (que gira), e o
 * jogador ligado que fosse junto chegaria a centenas de milhares de blocos em segundos (o cliente cai). Então a entidade fica numa {@link Anchor}
 * (o ponto da ligação mais o relativo andado desde ela, nos eixos do estaleiro, com a rotação fixa tomada na ligação). A posição VIRTUAL (a da
 * nave mais a atitude vezes {@code rel}, {@link Frame#virtualAt}) é a que o céu, o desenho dos veículos e a volta ao estaleiro usam; ela anda com
 * a nave, sem a entidade viajar. Deslocamentos de EVA são limitados por {@link EvaZones#FREE_RADIUS}, então a entidade fica a menos de ~1.000
 * blocos da âncora.
 *
 * <p>Maré (NÃO integrada, pendência): o jogador a {@code d} do centro da nave sente {@code 2·GM·d/r³} a mais que a nave, no relativo. Medido
 * no teste {@code EvaBridgeTest} com a órbita de teste da Terra: {@code 3,7e-4 b/t²} a 512 blocos (deriva de ~7 blocos em 200 ticks sem jato)
 * e {@code 3,4e-5 b/t²} a 48 blocos (~0,7 bloco em 200 ticks). A deriva do relativo segue linear, como a EVA pede.
 */
public final class EvaLink {
    /** Corpos que uma nave pode voar em volta; o índice é o que vai na rede. */
    private static final List<SolarSystem.Body> BODIES = List.of(SolarSystem.SUN, SolarSystem.EARTH, SolarSystem.MOON, SolarSystem.MARS, SolarSystem.VENUS, SolarSystem.MERCURY,
            SolarSystem.JUPITER, SolarSystem.IO, SolarSystem.EUROPA, SolarSystem.GANYMEDE, SolarSystem.CALLISTO, SolarSystem.CERES);
    /** Folga numérica nos limites da validação (blocos ou blocos por tick). */
    static final double SLACK = 1.0e-6;

    private EvaLink() {
    }

    /** Posição e velocidade do jogador nos eixos da caixa da nave (a posição é a partir do centro da caixa). */
    public record Rel(V3 rel, V3 relVel) {
        public static final Rel ZERO = new Rel(V3.ZERO, V3.ZERO);
    }

    /**
     * A âncora da ligação (fase 2c): onde a ENTIDADE do jogador fica na dimensão de espaço. Ela é {@code origin + ex·x + ey·y + ez·z} para o
     * relativo {@code (x, y, z)} nos eixos do estaleiro: {@code ex}, {@code ey} e {@code ez} são a imagem de cada eixo do estaleiro na dimensão
     * ({@link Frame#yardToWorld}), tomada no instante da ligação e fixa dali para a frente. A entidade anda só o que o jogador anda em relação à
     * nave, e não com a nave (ver a classe).
     */
    public record Anchor(V3 origin, V3 ex, V3 ey, V3 ez) {
        /** Sem ligação (pacotes de quem está solto). */
        public static final Anchor NONE = new Anchor(V3.ZERO, V3.ZERO, V3.ZERO, V3.ZERO);

        /**
         * A âncora no instante da ligação: a imagem dos eixos do estaleiro no ponto {@code rel} (pela pose {@code f}), e a origem de modo que a
         * entidade está exatamente em {@code f.at(rel)} nesse instante.
         */
        public static Anchor of(Frame f, Rel rel) {
            V3 ex = f.yardToWorld(rel.rel(), V3.of(new double[] {1, 0, 0}));
            V3 ey = f.yardToWorld(rel.rel(), V3.of(new double[] {0, 1, 0}));
            V3 ez = f.yardToWorld(rel.rel(), V3.of(new double[] {0, 0, 1}));
            V3 pos = f.at(rel.rel(), V3.ZERO).position();
            V3 along = ex.times(rel.rel().x()).plus(ey.times(rel.rel().y())).plus(ez.times(rel.rel().z()));
            return new Anchor(pos.minus(along), ex, ey, ez);
        }

        /** A variação {@code d} (em eixos do estaleiro) na dimensão: a parte linear da rotação fixa. */
        public V3 delta(V3 d) {
            return ex.times(d.x()).plus(ey.times(d.y())).plus(ez.times(d.z()));
        }

        /** A posição da entidade na dimensão de espaço para o relativo {@code rel}. */
        public V3 entity(V3 rel) {
            return origin.plus(delta(rel));
        }
    }

    /**
     * A pose da nave num instante: a órbita (posição e velocidade inerciais, relativas ao corpo), o relógio e a taxa dele, a atitude de estilo
     * foguete, o giro e a proa. Serve ao servidor (o tick) e ao cliente (a pose extrapolada do último pacote).
     */
    public record Frame(SolarSystem.Body body, double clock, double rate, V3 r, V3 v, Quaterniondc p, V3 spin, int bow) {
        /** Pose vazia (pacotes que não trazem nave). */
        public static final Frame NONE = new Frame(SolarSystem.EARTH, 0.0, 0.0, V3.ZERO, V3.ZERO, new Quaterniond(), V3.ZERO, 0);

        /** A pose da nave voando no relógio {@code clock}, com a taxa {@code rate} e a proa {@code bow}. */
        public static Frame of(ShipFlight.State s, double clock, double rate, int bow) {
            return new Frame(s.orbit().body(), clock, rate, s.orbit().r(), s.orbit().v(), new Quaterniond(s.attitude()), s.spin(), bow);
        }

        /** A pose do último passo do voo vivo (o relógio do fim do passo, como a correia sempre usou). */
        public static Frame of(ShipFlightTicker.Live live) {
            return of(live.state(), live.clockAfterStep(), live.rate(), live.arrangement().bow());
        }

        /**
         * A pose {@code k} ticks depois, para o cliente: a órbita pela propagação analítica ({@link Kepler}, sem empuxo) e a atitude pelo giro
         * constante, aplicado como o controle de atitude aplica ({@link AttitudeMath#rotateBody}). Sem empuxo é exata; com ele, o erro é da
         * ordem de metade da aceleração do motor vezes {@code k²}.
         */
        public Frame advanced(int k) {
            if (k <= 0) {
                return this;
            }
            Kepler.State s = Kepler.propagate(BodyPhysics.of(this.body).mu(), this.r, this.v, k);
            Quaterniond att = new Quaterniond(this.p);
            for (int i = 0; i < k; i++) {
                att = AttitudeMath.rotateBody(att, this.spin.x(), this.spin.z(), this.spin.y());
            }
            return new Frame(this.body, this.clock + k * this.rate, this.rate, s.r(), s.v(), att.normalize(), this.spin, this.bow);
        }

        /** A atitude dos eixos do estaleiro para os inerciais, com a proa desta pose ({@link ShipFlight#yardAttitude}). */
        public Quaterniond yardAttitude() {
            return ShipFlight.yardAttitude(this.p, this.bow);
        }

        /**
         * Posição e velocidade do jogador (relativas à nave, em eixos da caixa) na dimensão de espaço: o ponto a {@code rel} do centro, com a
         * velocidade da nave, o giro no ponto e a relativa girada ({@link EvaFrame}), levado pela correia da dimensão
         * ({@link FrameBridge#toSpaceDimension}).
         */
        public FrameBridge.Local at(V3 rel, V3 relVel) {
            Quaterniond q = yardAttitude();
            V3 offset = EvaFrame.toInertial(q, rel);
            V3 rInertial = this.r.plus(offset);
            V3 vInertial = EvaFrame.toInertialVelocity(this.v, this.spin, offset, q, relVel);
            return FrameBridge.toSpaceDimension(this.body, this.clock, this.rate, rInertial, vInertial);
        }

        /**
         * A posição VIRTUAL do jogador ligado na dimensão de espaço: a da nave mais a atitude vezes {@code rel} (o ponto de {@link #at} sem a
         * velocidade). É o que o céu e o desenho dos veículos veem; não é a posição da entidade ({@link Anchor}).
         */
        public V3 virtualAt(V3 rel) {
            return at(rel, V3.ZERO).position();
        }

        /**
         * Um vetor de velocidade dos eixos do estaleiro para os do espaço, no ponto {@code rel}. A conta de {@link #at} é linear na velocidade
         * relativa, e a parte linear é uma rotação: cada eixo do estaleiro vai para uma coluna fixa ({@link #column}).
         */
        public V3 yardToWorld(V3 rel, V3 e) {
            return column(rel, V3.of(new double[] {1, 0, 0})).times(e.x())
                    .plus(column(rel, V3.of(new double[] {0, 1, 0})).times(e.y()))
                    .plus(column(rel, V3.of(new double[] {0, 0, 1})).times(e.z()));
        }

        /** O inverso de {@link #yardToWorld} (a transposta, pois a parte linear é ortogonal): um vetor do espaço para os eixos do estaleiro. */
        public V3 worldToYard(V3 rel, V3 w) {
            return new V3(column(rel, V3.of(new double[] {1, 0, 0})).dot(w), column(rel, V3.of(new double[] {0, 1, 0})).dot(w),
                    column(rel, V3.of(new double[] {0, 0, 1})).dot(w));
        }

        /** A velocidade no espaço de um eixo do estaleiro (unitário), menos a de velocidade zero: a coluna da rotação. */
        private V3 column(V3 rel, V3 axis) {
            V3 base = at(rel, V3.ZERO).velocity();
            return at(rel, axis).velocity().minus(base);
        }

        /** O inverso de {@link #at}: o jogador na dimensão de espaço, em posição e velocidade relativas à nave. */
        public Rel relative(FrameBridge.Local l) {
            FlightState s = FrameBridge.fromSpaceDimension(this.body, this.clock, this.rate, l, 0.0);
            Quaterniond q = yardAttitude();
            V3 offset = s.r().minus(this.r);
            return new Rel(EvaFrame.toLocal(q, offset), EvaFrame.toLocalVelocity(this.v, this.spin, offset, q, s.v()));
        }
    }

    /**
     * A validação do servidor para o {@code next} que o cliente mandou, dado o {@code prev} aceito. A velocidade relativa muda no máximo pelo
     * jato ({@link EvaJet#ACCEL}) por tick e não passa de {@link EvaJet#MAX_SPEED} para cima (só cai, se já veio acima do limite pela entrada
     * na esfera); o deslocamento do tick é no máximo essa velocidade. {@code ticks} é quantos ticks se passaram desde a última leitura aceita.
     * Acima do limite corta no limite em vez de recusar o pacote, para o lag não expulsar o jogador.
     */
    public static Rel accept(Rel prev, Rel next, int ticks) {
        double steps = Math.max(1, ticks);
        double prevSpeed = prev.relVel().length();
        // acima do limite (vindo da entrada) a velocidade só pode cair; abaixo, o teto é o limite do jato
        double cap = prevSpeed > EvaJet.MAX_SPEED ? prevSpeed : EvaJet.MAX_SPEED;
        double excess = Math.max(0.0, prevSpeed - EvaJet.MAX_SPEED);
        V3 dv = EvaJet.clampLength(next.relVel().minus(prev.relVel()), EvaJet.ACCEL * steps + excess + SLACK);
        V3 relVel = EvaJet.clampLength(prev.relVel().plus(dv), cap + SLACK);
        // o deslocamento de cada tick é a velocidade que o jato ainda pode dar naquele tick
        double moveSpeed = Math.min(cap, prevSpeed + EvaJet.ACCEL * steps);
        V3 move = EvaJet.clampLength(next.rel().minus(prev.rel()), moveSpeed * steps + SLACK);
        return new Rel(prev.rel().plus(move), relVel);
    }

    /** O relativo está no raio de ligação ({@link EvaZones#FREE_RADIUS}, do centro da caixa). */
    public static boolean linkable(Rel rel) {
        return EvaZones.linkable(rel.rel().length());
    }

    // ---------------------------------------------------------------- rede

    /** Escreve um vetor (três doubles). */
    public static void writeV(ByteBuf buf, V3 v) {
        buf.writeDouble(v.x());
        buf.writeDouble(v.y());
        buf.writeDouble(v.z());
    }

    /** Lê um vetor escrito por {@link #writeV}. */
    public static V3 readV(ByteBuf buf) {
        return new V3(buf.readDouble(), buf.readDouble(), buf.readDouble());
    }

    /** Escreve a âncora (origem e os três eixos do estaleiro na dimensão). */
    public static void writeAnchor(ByteBuf buf, Anchor a) {
        writeV(buf, a.origin());
        writeV(buf, a.ex());
        writeV(buf, a.ey());
        writeV(buf, a.ez());
    }

    /** Lê a âncora escrita por {@link #writeAnchor}. */
    public static Anchor readAnchor(ByteBuf buf) {
        return new Anchor(readV(buf), readV(buf), readV(buf), readV(buf));
    }

    /** Escreve a pose da nave (corpo, relógio, órbita, atitude, giro e proa). */
    public static void writeFrame(ByteBuf buf, Frame f) {
        buf.writeInt(Math.max(0, BODIES.indexOf(f.body())));
        buf.writeDouble(f.clock());
        buf.writeDouble(f.rate());
        writeV(buf, f.r());
        writeV(buf, f.v());
        buf.writeDouble(f.p().x());
        buf.writeDouble(f.p().y());
        buf.writeDouble(f.p().z());
        buf.writeDouble(f.p().w());
        writeV(buf, f.spin());
        buf.writeInt(f.bow());
    }

    /** Lê a pose escrita por {@link #writeFrame}. */
    public static Frame readFrame(ByteBuf buf) {
        SolarSystem.Body body = BODIES.get(buf.readInt());
        double clock = buf.readDouble();
        double rate = buf.readDouble();
        V3 r = readV(buf);
        V3 v = readV(buf);
        Quaterniond p = new Quaterniond(buf.readDouble(), buf.readDouble(), buf.readDouble(), buf.readDouble());
        V3 spin = readV(buf);
        int bow = buf.readInt();
        return new Frame(body, clock, rate, r, v, p, spin, bow);
    }
}

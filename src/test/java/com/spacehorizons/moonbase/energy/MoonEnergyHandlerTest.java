package com.spacehorizons.moonbase.energy;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

import com.spacehorizons.moonbase.energy.EnergyMath.Role;

import net.neoforged.neoforge.transfer.transaction.Transaction;

/** A visão de FE (EnergyHandler): papéis, limites por chamada, conservação e desfazer de transação não confirmada. */
class MoonEnergyHandlerTest {
    private static final class Fake implements MoonEnergyHandler.Store {
        final Role role;
        final int capacity;
        int energy;
        int changed;

        Fake(Role role, int capacity, int energy) {
            this.role = role;
            this.capacity = capacity;
            this.energy = energy;
        }

        @Override
        public int energy() {
            return energy;
        }

        @Override
        public void setEnergyRaw(int value) {
            energy = Math.max(0, Math.min(capacity, value));
        }

        @Override
        public int capacity() {
            return capacity;
        }

        @Override
        public Role role() {
            return role;
        }

        @Override
        public void energyChanged() {
            changed++;
        }
    }

    private static int insert(MoonEnergyHandler h, int amount, boolean commit) {
        try (Transaction tx = Transaction.openRoot()) {
            int r = h.insert(amount, tx);
            if (commit) {
                tx.commit();
            }
            return r;
        }
    }

    private static int extract(MoonEnergyHandler h, int amount, boolean commit) {
        try (Transaction tx = Transaction.openRoot()) {
            int r = h.extract(amount, tx);
            if (commit) {
                tx.commit();
            }
            return r;
        }
    }

    @Test
    void painelSoExtrai() {
        Fake panel = new Fake(Role.PRODUCER, EnergyMath.PANEL_CAPACITY, 300);
        MoonEnergyHandler h = new MoonEnergyHandler(panel);
        assertEquals(0, insert(h, 50, true));
        assertEquals(300, panel.energy);
        assertEquals(200, extract(h, 1000, true), "no máximo TRANSFER_PER_TICK por chamada");
        assertEquals(100, panel.energy);
        assertEquals(1, panel.changed);
    }

    @Test
    void maquinaSoRecebe() {
        Fake machine = new Fake(Role.CONSUMER, EnergyMath.MACHINE_CAPACITY, 3_950);
        MoonEnergyHandler h = new MoonEnergyHandler(machine);
        assertEquals(0, extract(h, 10, true));
        assertEquals(50, insert(h, 200, true), "só cabe o que falta na capacidade");
        assertEquals(EnergyMath.MACHINE_CAPACITY, machine.energy);
    }

    @Test
    void bateriaEcaboRecebemEExtraem() {
        for (Role role : new Role[] {Role.STORAGE, Role.CABLE}) {
            Fake b = new Fake(role, 1_000, 0);
            MoonEnergyHandler h = new MoonEnergyHandler(b);
            assertEquals(200, insert(h, 5_000, true));
            assertEquals(70, extract(h, 70, true));
            assertEquals(130, b.energy);
            assertEquals(130, h.getAmountAsLong());
            assertEquals(1_000, h.getCapacityAsLong());
        }
    }

    @Test
    void transacaoNaoConfirmadaDesfaz() {
        Fake battery = new Fake(Role.STORAGE, EnergyMath.BATTERY_CAPACITY, 500);
        MoonEnergyHandler h = new MoonEnergyHandler(battery);
        assertEquals(200, insert(h, 200, false));
        assertEquals(500, battery.energy, "simulação não altera a energia");
        assertEquals(200, extract(h, 200, false));
        assertEquals(500, battery.energy);
        assertEquals(0, battery.changed);
    }

    @Test
    void conservaEnergiaNaTransferenciaPainelParaBateria() {
        Fake panel = new Fake(Role.PRODUCER, EnergyMath.PANEL_CAPACITY, 400);
        Fake battery = new Fake(Role.STORAGE, EnergyMath.BATTERY_CAPACITY, 0);
        MoonEnergyHandler from = new MoonEnergyHandler(panel);
        MoonEnergyHandler to = new MoonEnergyHandler(battery);
        try (Transaction tx = Transaction.openRoot()) {
            int accepted = to.insert(from.extract(400, tx), tx);
            tx.commit();
            assertEquals(200, accepted);
        }
        // o que foi extraído a mais do que o destino aceitou só se perderia se a transação fosse confirmada sem conferir;
        // o código do jogo insere primeiro e só tira do próprio bloco o que foi aceito (ver MoonBlockEntity#pushToForeign)
        assertEquals(200, battery.energy);
    }
}

package com.spacehorizons.moonbase.energy;

import com.spacehorizons.moonbase.energy.EnergyMath.Role;

import net.neoforged.neoforge.transfer.TransferPreconditions;
import net.neoforged.neoforge.transfer.energy.EnergyHandler;
import net.neoforged.neoforge.transfer.transaction.SnapshotJournal;
import net.neoforged.neoforge.transfer.transaction.TransactionContext;

/**
 * Visão de FE (Forge Energy, a API {@link EnergyHandler} do NeoForge 26.3) de um bloco de energia da base. Quem consulta
 * {@code Capabilities.Energy.BLOCK} (cabos, conversores e máquinas de outros mods) enxerga o mesmo número de FE que o bloco guarda: 1 FE = 1
 * unidade da energia da base, sem conversão.
 *
 * Papéis ({@link Role}): painel (produtor) só deixa extrair; bateria e cabo deixam extrair e inserir; máquina só deixa inserir. Cada chamada move
 * no máximo {@link EnergyMath#TRANSFER_PER_TICK} e nunca passa da capacidade nem tira mais do que há (a energia se conserva). As mudanças entram
 * no diário de transação do NeoForge, então uma simulação (transação não confirmada) desfaz tudo.
 */
public final class MoonEnergyHandler implements EnergyHandler {
    /** Onde o número de FE mora de fato (o block entity). */
    public interface Store {
        int energy();

        /** Grava a energia (já dentro de 0 e da capacidade) sem nenhuma regra de papel. */
        void setEnergyRaw(int value);

        int capacity();

        Role role();

        /** Chamado depois que uma transação raiz confirmada mudou a energia (para marcar o bloco como sujo). */
        void energyChanged();
    }

    private final Store store;
    private final Journal journal = new Journal();

    public MoonEnergyHandler(Store store) {
        this.store = store;
    }

    /** Se de fora se pode tirar energia deste bloco. */
    public static boolean canExtract(Role role) {
        return role != Role.CONSUMER;
    }

    /** Se de fora se pode pôr energia neste bloco. */
    public static boolean canInsert(Role role) {
        return role != Role.PRODUCER;
    }

    @Override
    public long getAmountAsLong() {
        return store.energy();
    }

    @Override
    public long getCapacityAsLong() {
        return store.capacity();
    }

    @Override
    public int insert(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        if (!canInsert(store.role())) {
            return 0;
        }
        int inserted = Math.min(EnergyMath.space(store.energy(), store.capacity()), Math.min(amount, EnergyMath.TRANSFER_PER_TICK));
        if (inserted > 0) {
            journal.updateSnapshots(transaction);
            store.setEnergyRaw(store.energy() + inserted);
        }
        return Math.max(0, inserted);
    }

    @Override
    public int extract(int amount, TransactionContext transaction) {
        TransferPreconditions.checkNonNegative(amount);
        if (!canExtract(store.role())) {
            return 0;
        }
        int extracted = Math.min(store.energy(), Math.min(amount, EnergyMath.TRANSFER_PER_TICK));
        if (extracted > 0) {
            journal.updateSnapshots(transaction);
            store.setEnergyRaw(store.energy() - extracted);
        }
        return Math.max(0, extracted);
    }

    private final class Journal extends SnapshotJournal<Integer> {
        @Override
        protected Integer createSnapshot() {
            return store.energy();
        }

        @Override
        protected void revertToSnapshot(Integer snapshot) {
            store.setEnergyRaw(snapshot);
        }

        @Override
        protected void onRootCommit(Integer originalState) {
            if (store.energy() != originalState) {
                store.energyChanged();
            }
        }
    }
}

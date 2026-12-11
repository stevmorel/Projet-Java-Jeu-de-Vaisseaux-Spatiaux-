package com.spacegame.client;

import com.spacegame.model.GameSnapshot;
import com.spacegame.model.PlayerInput;
import com.spacegame.simulation.FixedTimestepLoop;
import com.spacegame.simulation.SimulationEngine;

import java.util.List;

/** Partie solo : la simulation tourne dans le même processus que l'affichage. */
public final class SoloSession implements GameSession {

    public static final int PLAYER_ID = 1;

    private final SimulationEngine world = new SimulationEngine();
    private final FixedTimestepLoop loop = new FixedTimestepLoop(world);

    public SoloSession(String name, int modelId) {
        world.addShip(PLAYER_ID, name, modelId);
        loop.start();
    }

    @Override
    public void useItem(com.spacegame.model.ItemType item) {
        world.useItem(PLAYER_ID, item);
    }

    @Override
    public void requestCapture() {
        world.requestCapture(PLAYER_ID);
    }

    @Override
    public void declareTerritories(String list) {
        com.spacegame.network.GameServer.applyTerritories(world, PLAYER_ID, list);
    }

    @Override
    public GameSnapshot snapshot() {
        return loop.latestSnapshot();
    }

    @Override
    public int localPlayerId() {
        return PLAYER_ID;
    }

    @Override
    public void setInput(PlayerInput input) {
        world.setInput(PLAYER_ID, input);
    }

    @Override
    public boolean isOnline() {
        return false;
    }

    @Override
    public String statusLine() {
        return "Mode solo";
    }

    @Override
    public List<String> lobbyPlayers() {
        return List.of();
    }

    @Override
    public boolean canControlMatch() {
        return false;
    }

    @Override
    public void startMatch() {
        // une partie solo démarre immédiatement
    }

    @Override
    public void endMatch() {
        // la partie solo se termine en revenant au menu
    }

    @Override
    public void setPaused(boolean paused) {
        loop.setPaused(paused);
    }

    @Override
    public void adjustLevel(int delta) {
        world.adjustShipLevel(PLAYER_ID, delta);
    }

    @Override
    public void close() {
        loop.stop();
    }
}

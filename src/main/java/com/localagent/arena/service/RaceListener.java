package com.localagent.arena.service;

import java.util.List;
import com.localagent.arena.dto.RaceFinish;
import com.localagent.arena.dto.RaceUpdate;

/** Quien quiere ver la carrera mientras ocurre. */
public interface RaceListener {

    RaceListener NONE = new RaceListener() {
        @Override
        public void started(List<String> models) { }

        @Override
        public void update(RaceUpdate update) { }

        @Override
        public void finish(RaceFinish finish) { }
    };

    /** Los modelos ya están listos y salen ahora. */
    void started(List<String> models);

    /** Se llama desde dos hilos a la vez: quien implemente esto debe aguantarlo. */
    void update(RaceUpdate update);

    void finish(RaceFinish finish);
}

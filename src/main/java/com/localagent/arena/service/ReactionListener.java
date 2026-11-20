package com.localagent.arena.service;

import java.util.List;
import com.localagent.arena.dto.ReactionFinish;

/** Quien quiere ver la carrera de reacción mientras ocurre. Se llama desde dos hilos a la vez. */
public interface ReactionListener {

    ReactionListener NONE = new ReactionListener() {
        @Override
        public void started(List<String> models) { }

        @Override
        public void finish(ReactionFinish finish) { }
    };

    /** Los modelos ya están listos y salen ahora. */
    void started(List<String> models);

    void finish(ReactionFinish finish);
}

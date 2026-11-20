package com.localagent.arena.service;

import com.localagent.agent.model.Progress;
import com.localagent.arena.model.DuelRun;

/** Quien quiere ver el duelo mientras ocurre: cada avance del modelo y cada jugada terminada. */
public interface DuelListener {

    DuelListener NONE = new DuelListener() {
        @Override
        public void progress(String model, int round, Progress progress) { }

        @Override
        public void run(DuelRun run) { }
    };

    void progress(String model, int round, Progress progress);

    void run(DuelRun run);
}

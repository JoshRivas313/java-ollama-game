package com.localagent.arena.dto;

import java.util.List;
import com.localagent.arena.model.DuelRun;

public record DuelReport(String situation, String label, String hint, int rounds, List<DuelRun> runs, List<DuelSummary> summaries,
                         String answer, String interpretation) {
}

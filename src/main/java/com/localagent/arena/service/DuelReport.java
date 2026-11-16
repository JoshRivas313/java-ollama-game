package com.localagent.arena.service;

import java.util.List;

public record DuelReport(String situation, String label, String hint, int rounds, List<DuelRun> runs, List<DuelSummary> summaries,
                         String answer, String interpretation) {
}

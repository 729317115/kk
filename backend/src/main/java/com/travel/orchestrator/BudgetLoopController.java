package com.travel.orchestrator;

import com.travel.agent.BudgetAgent;
import com.travel.model.BudgetBreakdown;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class BudgetLoopController {

    private static final Logger log = LoggerFactory.getLogger(BudgetLoopController.class);
    private static final int MAX_ROUNDS = 3;

    private final ParallelExecutor parallelExecutor;
    private final BudgetAgent budgetAgent;

    public BudgetLoopController(ParallelExecutor parallelExecutor, BudgetAgent budgetAgent) {
        this.parallelExecutor = parallelExecutor;
        this.budgetAgent = budgetAgent;
    }

    public void run(TravelPlanState state) {
        if (state.getPlanningState() == PlanningState.FAILED) {
            return;
        }

        for (int round = 0; round < MAX_ROUNDS; round++) {
            state.setAdjustmentRound(round);
            log.info("Budget loop round={} budgetPressureLevel={}", round, state.getBudgetPressureLevel());

            parallelExecutor.runParallel(state);
            if (state.getPlanningState() == PlanningState.FAILED) {
                return;
            }

            budgetAgent.run(state);
            if (state.getPlanningState() == PlanningState.FAILED) {
                return;
            }

            BudgetBreakdown breakdown = state.getBudgetBreakdown();
            if (breakdown != null && breakdown.isWithinBudget()) {
                state.setPlanningState(PlanningState.BUDGET_RESOLVED);
                log.info("Budget resolved within allowed range");
                return;
            }

            boolean lastRound = round == MAX_ROUNDS - 1;
            if (lastRound) {
                state.setPlanningState(PlanningState.BUDGET_RESOLVED);
                log.warn("Reached maximum adjustment rounds and the plan may still exceed budget");
                return;
            }

            if (!budgetAgent.applyProgressiveAdjustment(state)) {
                state.setPlanningState(PlanningState.BUDGET_RESOLVED);
                return;
            }
        }
    }
}

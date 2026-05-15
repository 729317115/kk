package com.travel.orchestrator;

import com.travel.agent.DestinationAgent;
import com.travel.agent.EvaluatorAgent;
import com.travel.agent.PreferenceAgent;
import com.travel.agent.SupervisorAgent;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import com.travel.model.UserPreferences;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
public class TravelPlanningPipeline {

    private static final Logger log = LoggerFactory.getLogger(TravelPlanningPipeline.class);

    private final PreferenceAgent preferenceAgent;
    private final DestinationAgent destinationAgent;
    private final BudgetLoopController budgetLoopController;
    private final SupervisorAgent supervisorAgent;
    private final EvaluatorAgent evaluatorAgent;

    public TravelPlanningPipeline(
            PreferenceAgent preferenceAgent,
            DestinationAgent destinationAgent,
            BudgetLoopController budgetLoopController,
            SupervisorAgent supervisorAgent,
            EvaluatorAgent evaluatorAgent) {
        this.preferenceAgent = preferenceAgent;
        this.destinationAgent = destinationAgent;
        this.budgetLoopController = budgetLoopController;
        this.supervisorAgent = supervisorAgent;
        this.evaluatorAgent = evaluatorAgent;
    }

    public TravelPlanState execute(UserPreferences rawPreferences) {
        TravelPlanState state = TravelPlanState.builder()
                .preferences(rawPreferences)
                .planningState(PlanningState.INITIAL)
                .adjustmentRound(0)
                .budgetPressureLevel(0)
                .build();

        supervisorAgent.supervise(state, "BEFORE_PREFERENCES");
        log.info("Pipeline starts: PreferenceAgent");
        preferenceAgent.run(state);
        if (state.getPlanningState() == PlanningState.FAILED) {
            return state;
        }

        supervisorAgent.supervise(state, "AFTER_PREFERENCES");
        log.info("Pipeline continues: DestinationAgent");
        destinationAgent.run(state);
        if (state.getPlanningState() == PlanningState.FAILED) {
            return state;
        }

        supervisorAgent.supervise(state, "AFTER_DESTINATION");
        log.info("Pipeline continues: BudgetLoop");
        budgetLoopController.run(state);

        if (state.getPlanningState() != PlanningState.FAILED) {
            supervisorAgent.supervise(state, "BEFORE_EVALUATION");
            evaluatorAgent.run(state);
        }

        if (state.getPlanningState() != PlanningState.FAILED) {
            state.setPlanningState(PlanningState.COMPLETE);
        }
        log.info("Pipeline finished, state={}", state.getPlanningState());
        return state;
    }
}

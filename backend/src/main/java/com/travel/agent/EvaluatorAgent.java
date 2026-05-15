package com.travel.agent;

import com.travel.ai.service.PlanEvaluationAiService;
import com.travel.model.BudgetBreakdown;
import com.travel.model.PlanEvaluation;
import com.travel.model.PlanningState;
import com.travel.model.TravelPlanState;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class EvaluatorAgent extends BaseAgent {

    private final PlanEvaluationAiService planEvaluationAiService;

    public EvaluatorAgent(PlanEvaluationAiService planEvaluationAiService) {
        this.planEvaluationAiService = planEvaluationAiService;
    }

    @Override
    protected void execute(TravelPlanState state) {
        if (state.getPlanningState() == PlanningState.FAILED) {
            return;
        }

        PlanEvaluation evaluation = planEvaluationAiService.evaluate(state)
                .orElseGet(() -> ruleBasedEvaluation(state));
        state.setPlanEvaluation(evaluation);
        log.info("Plan evaluation completed: score={} summary={}", evaluation.getScore(), evaluation.getSummary());
    }

    @Override
    protected String summarizeOutput(TravelPlanState state) {
        if (state == null || state.getPlanEvaluation() == null || state.getPlanningState() == PlanningState.FAILED) {
            return super.summarizeOutput(state);
        }
        return "score=%d risks=%d suggestions=%d".formatted(
                state.getPlanEvaluation().getScore(),
                state.getPlanEvaluation().getRisks().size(),
                state.getPlanEvaluation().getImprovementSuggestions().size()
        );
    }

    private PlanEvaluation ruleBasedEvaluation(TravelPlanState state) {
        int score = 80;
        List<String> strengths = new ArrayList<>();
        List<String> risks = new ArrayList<>();
        List<String> suggestions = new ArrayList<>();

        if (state.getSelectedDestination() != null) {
            strengths.add("已选择明确目的地：" + state.getSelectedDestination().getCity());
        } else {
            score -= 25;
            risks.add("缺少目的地推荐结果");
        }

        BudgetBreakdown budget = state.getBudgetBreakdown();
        if (budget != null && budget.isWithinBudget()) {
            strengths.add("预算检查通过");
        } else if (budget != null) {
            score -= 20;
            risks.add("当前方案超出预算，总费用：" + budget.getTotal());
            suggestions.add("优先压缩航班和酒店成本，再减少付费活动");
        } else {
            score -= 15;
            risks.add("缺少预算评估结果");
        }

        if (state.getFlightSearchResult() == null) {
            score -= 10;
            risks.add("缺少航班方案");
        }
        if (state.getHotelSearchResult() == null) {
            score -= 10;
            risks.add("缺少酒店方案");
        }
        if (state.getActivitySearchResult() == null) {
            score -= 10;
            risks.add("缺少活动安排");
        }

        score = Math.max(0, Math.min(100, score));
        return PlanEvaluation.builder()
                .score(score)
                .summary(score >= 80 ? "计划整体完整，可进一步优化成本。" : "计划已生成，但仍存在明显风险，需要继续优化。")
                .strengths(strengths)
                .risks(risks)
                .improvementSuggestions(suggestions)
                .build();
    }
}

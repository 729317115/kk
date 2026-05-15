export type TaskStatus = 'SUBMITTED' | 'RUNNING' | 'PLANNED' | 'SUCCESS' | 'FAILED' | 'DEGRADED' | string;

export type ProgressEventType = 'TASK' | 'AGENT' | 'TOOL' | 'SSE' | string;

export interface PlanningTask {
  taskId: string;
  taskType: string;
  status: TaskStatus;
  requestSummary: string;
  errorMessage?: string | null;
  submittedAt?: string | null;
  startedAt?: string | null;
  completedAt?: string | null;
  latencyMs: number;
  result?: ChatPlanResponse | TravelPlanState | null;
}

export interface PlanningProgressEvent {
  eventId: string;
  taskId: string;
  type: ProgressEventType;
  name: string;
  status: string;
  summary?: string | null;
  errorMessage?: string | null;
  occurredAt?: string | null;
}

export interface ChatPlanResponse {
  sessionId: string;
  status: string;
  reply: string;
  missingFields: string[];
  preferences?: UserPreferences | null;
  plan?: TravelPlanState | null;
}

export interface UserPreferences {
  budget?: number | null;
  style?: string | null;
  startDate?: string | null;
  endDate?: string | null;
  departureCity?: string | null;
  travelers?: number | null;
  interests?: string[];
}

export interface Destination {
  city?: string | null;
  country?: string | null;
  description?: string | null;
  highlights?: string[];
  safetyScore?: number | null;
}

export interface Flight {
  airline?: string | null;
  flightNo?: string | null;
  price?: number | null;
  duration?: string | null;
  stops?: number | null;
}

export interface FlightSearchResult {
  flights?: Flight[];
  recommended?: Flight | null;
  totalCost?: number | null;
  degraded?: boolean;
  degradationReason?: string | null;
}

export interface Hotel {
  name?: string | null;
  city?: string | null;
  starRating?: number | null;
  pricePerNight?: number | null;
  amenities?: string[];
}

export interface HotelSearchResult {
  hotels?: Hotel[];
  recommended?: Hotel | null;
  totalCost?: number | null;
  degraded?: boolean;
  degradationReason?: string | null;
}

export interface Activity {
  name?: string | null;
  category?: string | null;
  price?: number | null;
  duration?: string | null;
  timeSlot?: string | null;
}

export interface DayPlan {
  date?: string | null;
  activities?: Activity[];
  dayCost?: number | null;
}

export interface ActivitySearchResult {
  dayPlans?: DayPlan[];
  totalCost?: number | null;
  degraded?: boolean;
  degradationReason?: string | null;
}

export interface BudgetBreakdown {
  flightCost?: number | null;
  hotelCost?: number | null;
  activityCost?: number | null;
  total?: number | null;
  budget?: number | null;
  withinBudget?: boolean;
  suggestions?: string[];
}

export interface AgentExecutionRecord {
  executionId: string;
  agentName: string;
  status: string;
  planningStateBefore?: string | null;
  planningStateAfter?: string | null;
  inputSummary?: string | null;
  outputSummary?: string | null;
  errorMessage?: string | null;
  startedAt?: string | null;
  endedAt?: string | null;
  latencyMs?: number | null;
}

export interface ToolExecutionRecord {
  executionId: string;
  toolName: string;
  status: string;
  inputSummary?: string | null;
  outputSummary?: string | null;
  errorMessage?: string | null;
  startedAt?: string | null;
  endedAt?: string | null;
  latencyMs?: number | null;
}

export interface SupervisorDecision {
  phase?: string | null;
  decision?: string | null;
  reason?: string | null;
  decidedAt?: string | null;
  nextAgents?: string[];
}

export interface PlanEvaluation {
  score?: number | null;
  summary?: string | null;
  strengths?: string[];
  risks?: string[];
  improvementSuggestions?: string[];
}

export interface TravelPlanState {
  preferences?: UserPreferences | null;
  selectedDestination?: Destination | null;
  flightSearchResult?: FlightSearchResult | null;
  hotelSearchResult?: HotelSearchResult | null;
  activitySearchResult?: ActivitySearchResult | null;
  budgetBreakdown?: BudgetBreakdown | null;
  planningState?: string | null;
  agentExecutions?: AgentExecutionRecord[];
  toolExecutions?: ToolExecutionRecord[];
  supervisorDecisions?: SupervisorDecision[];
  planEvaluation?: PlanEvaluation | null;
  adjustmentRound?: number;
  budgetPressureLevel?: number;
  errorMessage?: string | null;
}

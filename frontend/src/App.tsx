import { useEffect, useMemo, useRef, useState, type ReactNode, type RefObject } from 'react';
import {
  Activity,
  AlertTriangle,
  Bot,
  CheckCircle2,
  CircleDollarSign,
  Clock3,
  Compass,
  Hotel,
  Loader2,
  Map,
  Plane,
  RefreshCw,
  Route,
  Send,
  ServerCog,
  Sparkles,
  TerminalSquare,
  XCircle,
} from 'lucide-react';
import { AnimatePresence, motion } from 'motion/react';
import { createTaskEventSource, fetchTask, fetchTaskHistory, submitChatTask } from './api';
import type {
  AgentExecutionRecord,
  ChatPlanResponse,
  PlanningProgressEvent,
  PlanningTask,
  ToolExecutionRecord,
  TravelPlanState,
} from './types';

const SAMPLE_PROMPT = '我想从北京出发，预算10000，2026年5月1日到5月5日，两个人，想轻松一点玩';
const FINAL_STATUSES = new Set(['COMPLETED', 'PLANNED', 'SUCCESS', 'FAILED', 'DEGRADED']);

interface ChatMessage {
  id: string;
  role: 'user' | 'assistant';
  content: string;
  status?: string;
}

function isPlanningTask(value: PlanningTask | ChatPlanResponse): value is PlanningTask {
  return 'taskId' in value;
}

function unwrapPlan(task?: PlanningTask | null): TravelPlanState | null {
  const result = task?.result;
  if (!result) return null;
  if ('plan' in (result as ChatPlanResponse)) {
    return (result as ChatPlanResponse).plan ?? null;
  }
  return result as TravelPlanState;
}

function unwrapReply(task?: PlanningTask | null): string {
  const result = task?.result;
  if (result && 'reply' in (result as ChatPlanResponse)) {
    return (result as ChatPlanResponse).reply ?? '';
  }
  return '';
}

export default function App() {
  const [input, setInput] = useState(SAMPLE_PROMPT);
  const [sessionId, setSessionId] = useState<string | undefined>();
  const [task, setTask] = useState<PlanningTask | null>(null);
  const [events, setEvents] = useState<PlanningProgressEvent[]>([]);
  const [messages, setMessages] = useState<ChatMessage[]>([]);
  const [isSubmitting, setIsSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const eventSourceRef = useRef<EventSource | null>(null);
  const chatEndRef = useRef<HTMLDivElement | null>(null);

  const plan = useMemo(() => unwrapPlan(task), [task]);
  const reply = useMemo(() => unwrapReply(task), [task]);
  const latestEvent = events[events.length - 1];
  const budget = plan?.budgetBreakdown;
  const destination = plan?.selectedDestination;
  const budgetPercent = budget?.budget ? Math.min(120, Math.round(((budget.total ?? 0) / budget.budget) * 100)) : 0;

  useEffect(() => {
    return () => {
      eventSourceRef.current?.close();
    };
  }, []);

  useEffect(() => {
    chatEndRef.current?.scrollIntoView({ behavior: 'smooth', block: 'end' });
  }, [messages]);

  async function refreshTask(taskId = task?.taskId) {
    if (!taskId) return;
    const next = await fetchTask(taskId);
    setTask(next);
    const response = next.result as ChatPlanResponse | undefined;
    if (response?.sessionId) {
      setSessionId(response.sessionId);
    }
  }

  async function handleSubmit() {
    const message = input.trim();
    if (!message || isSubmitting) return;

    const userMessageId = createMessageId('user');
    const assistantMessageId = createMessageId('assistant');
    setIsSubmitting(true);
    setError(null);
    setEvents([]);
    setInput('');
    setMessages((prev) => [
      ...prev,
      { id: userMessageId, role: 'user', content: message },
      { id: assistantMessageId, role: 'assistant', content: '正在思考...', status: 'PENDING' },
    ]);
    eventSourceRef.current?.close();

    try {
      const submitted = await submitChatTask(message, sessionId);
      if (isPlanningTask(submitted)) {
        setTask(submitted);
        updateAssistantMessage(assistantMessageId, '已识别为旅行规划需求，正在启动多智能体规划。', 'SUBMITTED');
        attachTaskStream(submitted.taskId);
      } else {
        setSessionId(submitted.sessionId);
        setTask({
          taskId: '',
          taskType: 'CHAT',
          status: submitted.status,
          requestSummary: message,
          latencyMs: 0,
          result: submitted,
        });
        updateAssistantMessage(assistantMessageId, submitted.reply, submitted.status);
      }
    } catch (err) {
      const message = err instanceof Error ? err.message : String(err);
      setError(message);
      updateAssistantMessage(assistantMessageId, message, 'FAILED');
    } finally {
      setIsSubmitting(false);
    }
  }

  function updateAssistantMessage(id: string, content: string, status?: string) {
    setMessages((prev) => prev.map((item) => (item.id === id ? { ...item, content, status } : item)));
  }

  async function attachTaskStream(taskId: string) {
    const history = await fetchTaskHistory(taskId).catch(() => []);
    setEvents(history);

    const source = createTaskEventSource(taskId);
    eventSourceRef.current = source;

    const handleEvent = (message: MessageEvent) => {
      const event = JSON.parse(message.data) as PlanningProgressEvent;
      setEvents((prev) => {
        if (prev.some((item) => item.eventId === event.eventId)) return prev;
        return [...prev, event];
      });

      if (event.type === 'TASK' && FINAL_STATUSES.has(event.status)) {
        void refreshTask(taskId).finally(() => source.close());
      }
    };

    source.addEventListener('task', handleEvent);
    source.addEventListener('agent', handleEvent);
    source.addEventListener('tool', handleEvent);
    source.addEventListener('sse', handleEvent);
    source.onerror = () => {
      void refreshTask(taskId).catch(() => undefined);
    };
  }

  return (
    <div className="min-h-screen bg-background text-on-surface">
      <header className="border-b border-outline-variant bg-surface-container">
        <div className="mx-auto flex h-16 max-w-max-width items-center justify-between px-6">
          <div className="flex items-center gap-3">
            <div className="grid h-10 w-10 place-items-center rounded-lg border border-outline-variant bg-surface-container-high">
              <Compass className="text-primary" size={22} />
            </div>
            <div>
              <h1 className="text-lg font-bold">智能旅行规划工作台</h1>
              <p className="text-xs text-on-surface-variant">Multi-Agent planning console</p>
            </div>
          </div>

          <div className="hidden items-center gap-4 md:flex">
            <StatusPill status={task?.status ?? 'IDLE'} />
            <span className="font-mono text-xs text-on-surface-variant">{task?.taskId ? `task ${task.taskId.slice(0, 8)}` : 'no task'}</span>
          </div>
        </div>
      </header>

      <div className="mx-auto grid max-w-max-width grid-cols-1 gap-6 px-6 py-6 xl:grid-cols-[280px_minmax(0,1fr)_360px]">
        <aside className="hidden rounded-lg border border-outline-variant bg-surface-container-low p-4 xl:block">
          <div className="mb-5 flex items-center gap-3">
            <Bot className="text-secondary" size={22} />
            <div>
              <div className="status-label text-on-surface">Agent Stack</div>
              <div className="text-xs text-on-surface-variant">Supervisor driven workflow</div>
            </div>
          </div>
          <AgentRail events={events} />
        </aside>

        <main className="flex min-w-0 flex-col gap-6">
          <section className="rounded-lg border border-outline-variant bg-surface p-5">
            <div className="mb-3 flex items-center justify-between gap-3">
              <div>
                <div className="status-label text-primary">Natural Language Input</div>
                <h2 className="mt-1 text-xl font-semibold">告诉系统你的旅行需求</h2>
              </div>
              <button
                type="button"
                onClick={() => setInput(SAMPLE_PROMPT)}
                className="grid h-9 w-9 place-items-center rounded-md border border-outline-variant text-on-surface-variant transition hover:bg-surface-container-high hover:text-on-surface"
                title="Use sample prompt"
              >
                <Sparkles size={18} />
              </button>
            </div>

            <div className="relative">
              <textarea
                value={input}
                onChange={(event) => setInput(event.target.value)}
                onKeyDown={(event) => {
                  if (event.key === 'Enter' && !event.shiftKey) {
                    event.preventDefault();
                    void handleSubmit();
                  }
                }}
                className="h-28 w-full resize-none rounded-md border border-outline-variant bg-surface-container p-4 pr-14 text-sm leading-6 text-on-surface outline-none transition focus:border-primary"
                placeholder="例如：从北京出发，预算10000，5天，两个人，轻松一点..."
              />
              <button
                type="button"
                onClick={() => void handleSubmit()}
                disabled={isSubmitting || !input.trim()}
                className="absolute bottom-3 right-3 grid h-10 w-10 place-items-center rounded-md bg-primary-container text-on-primary-container transition hover:brightness-110 disabled:cursor-not-allowed disabled:opacity-50"
                title="Submit task"
              >
                {isSubmitting ? <Loader2 className="animate-spin" size={18} /> : <Send size={18} />}
              </button>
            </div>

            {error && (
              <div className="mt-3 rounded-md border border-error/40 bg-error/10 px-3 py-2 text-sm text-error">
                {error}
              </div>
            )}

            <ChatThread messages={messages} endRef={chatEndRef} />
          </section>

          <section className="grid grid-cols-1 gap-4 lg:grid-cols-4">
            <MetricCard icon={<Map size={19} />} label="目的地" value={destination ? `${destination.city}, ${destination.country}` : '--'} />
            <MetricCard icon={<CircleDollarSign size={19} />} label="预算使用" value={budget?.total ? money(budget.total) : '--'} hint={budget?.budget ? `/ ${money(budget.budget)}` : undefined} />
            <MetricCard icon={<RefreshCw size={19} />} label="调整轮次" value={`${plan?.adjustmentRound ?? 0}`} hint={`压力 ${plan?.budgetPressureLevel ?? 0}`} />
            <MetricCard icon={<Activity size={19} />} label="质量评分" value={`${plan?.planEvaluation?.score ?? '--'}`} hint={plan?.planningState ?? task?.status ?? 'IDLE'} />
          </section>

          <section className="grid grid-cols-1 gap-6 2xl:grid-cols-[1fr_320px]">
            <div className="flex min-w-0 flex-col gap-5">
              <DestinationPanel plan={plan} />
              <TransportPanel plan={plan} />
              <ItineraryPanel plan={plan} />
            </div>

            <div className="flex flex-col gap-5">
              <BudgetPanel plan={plan} percent={budgetPercent} />
              <EvaluationPanel plan={plan} />
            </div>
          </section>
        </main>

        <aside className="rounded-lg border border-outline-variant bg-surface-container-lowest">
          <div className="border-b border-outline-variant p-4">
            <div className="flex items-center justify-between">
              <div>
                <div className="status-label text-tertiary">Live Execution</div>
                <p className="mt-1 text-sm text-on-surface-variant">{latestEvent?.summary ?? reply ?? '等待任务提交'}</p>
              </div>
              {task?.status === 'RUNNING' && <Loader2 className="animate-spin text-primary" size={20} />}
            </div>
          </div>
          <EventTimeline events={events} agentRecords={plan?.agentExecutions ?? []} toolRecords={plan?.toolExecutions ?? []} />
        </aside>
      </div>
    </div>
  );
}

function AgentRail({ events }: { events: PlanningProgressEvent[] }) {
  const agentNames = ['SupervisorAgent', 'PreferenceAgent', 'DestinationAgent', 'FlightAgent', 'HotelAgent', 'ActivityAgent', 'BudgetAgent', 'EvaluatorAgent'];
  return (
    <div className="space-y-2">
      {agentNames.map((name) => {
        const latest = [...events].reverse().find((event) => event.type === 'AGENT' && event.name === name);
        return (
          <div key={name} className="flex items-center justify-between rounded-md border border-outline-variant bg-surface-container px-3 py-2">
            <span className="text-sm font-medium">{name}</span>
            <StatusDot status={latest?.status ?? 'WAITING'} />
          </div>
        );
      })}
    </div>
  );
}

function ChatThread({ messages, endRef }: { messages: ChatMessage[]; endRef: RefObject<HTMLDivElement | null> }) {
  if (messages.length === 0) return null;

  return (
    <div className="mt-4 max-h-[360px] space-y-3 overflow-y-auto rounded-md border border-outline-variant bg-surface-container-low p-4 no-scrollbar">
      {messages.map((message) => (
        <div key={message.id} className={`flex items-start gap-3 ${message.role === 'user' ? 'justify-end' : ''}`}>
          {message.role === 'assistant' && (
            <div className="grid h-8 w-8 shrink-0 place-items-center rounded-md bg-secondary-container text-on-secondary-container">
              <Bot size={17} />
            </div>
          )}
          <div
            className={`max-w-[85%] whitespace-pre-wrap rounded-md px-3 py-2 text-sm leading-6 ${
              message.role === 'user'
                ? 'bg-primary-container text-on-primary-container'
                : message.status === 'FAILED'
                  ? 'border border-error/40 bg-error/10 text-error'
                  : 'bg-surface text-on-surface'
            }`}
          >
            {message.content}
          </div>
        </div>
      ))}
      <div ref={endRef} />
    </div>
  );
}

function DestinationPanel({ plan }: { plan: TravelPlanState | null }) {
  const destination = plan?.selectedDestination;
  return (
    <section className="overflow-hidden rounded-lg border border-outline-variant bg-surface">
      <div className="border-b border-outline-variant p-5">
        <div className="status-label text-primary">Destination</div>
        <h2 className="mt-1 text-2xl font-bold">{destination ? `${destination.city}, ${destination.country}` : '等待目的地推荐'}</h2>
        <p className="mt-2 text-sm leading-6 text-on-surface-variant">{destination?.description ?? '任务完成后会展示目的地描述、亮点和安全评分。'}</p>
      </div>
      <div className="grid grid-cols-1 gap-4 p-5 md:grid-cols-[1fr_140px]">
        <div className="flex flex-wrap gap-2">
          {(destination?.highlights?.length ? destination.highlights : ['偏好解析', '目的地推荐', '预算控制']).map((item) => (
            <span key={item} className="rounded-md bg-surface-container-high px-3 py-2 text-xs text-on-surface-variant">
              {item}
            </span>
          ))}
        </div>
        <div className="rounded-md border border-outline-variant bg-surface-container p-3 text-center">
          <div className="status-label text-outline">Safety</div>
          <div className="mt-2 text-3xl font-bold text-secondary">{destination?.safetyScore ?? '--'}</div>
        </div>
      </div>
    </section>
  );
}

function TransportPanel({ plan }: { plan: TravelPlanState | null }) {
  const flight = plan?.flightSearchResult?.recommended;
  const hotel = plan?.hotelSearchResult?.recommended;
  return (
    <section className="grid grid-cols-1 gap-5 lg:grid-cols-2">
      <InfoCard icon={<Plane size={21} />} title="推荐航班" degraded={plan?.flightSearchResult?.degraded}>
        <div className="text-lg font-bold">{flight ? `${flight.airline} ${flight.flightNo}` : '等待航班规划'}</div>
        <div className="mt-2 text-sm text-on-surface-variant">
          {flight ? `${flight.duration ?? '--'} · ${flight.stops ?? 0} 次中转 · ${money(flight.price)}` : 'FlightAgent 会选择候选航班中的推荐项。'}
        </div>
        <CandidateCount count={plan?.flightSearchResult?.flights?.length ?? 0} total={plan?.flightSearchResult?.totalCost} />
      </InfoCard>

      <InfoCard icon={<Hotel size={21} />} title="推荐酒店" degraded={plan?.hotelSearchResult?.degraded}>
        <div className="text-lg font-bold">{hotel?.name ?? '等待酒店规划'}</div>
        <div className="mt-2 text-sm text-on-surface-variant">
          {hotel ? `${hotel.city ?? '--'} · ${hotel.starRating ?? '--'} 星 · ${money(hotel.pricePerNight)}/晚` : 'HotelAgent 会根据预算压力选择住宿方案。'}
        </div>
        <CandidateCount count={plan?.hotelSearchResult?.hotels?.length ?? 0} total={plan?.hotelSearchResult?.totalCost} />
      </InfoCard>
    </section>
  );
}

function ItineraryPanel({ plan }: { plan: TravelPlanState | null }) {
  const days = plan?.activitySearchResult?.dayPlans ?? [];
  return (
    <section className="rounded-lg border border-outline-variant bg-surface p-5">
      <div className="mb-5 flex items-center justify-between">
        <div>
          <div className="status-label text-primary">Daily Itinerary</div>
          <h2 className="mt-1 text-xl font-semibold">每日活动安排</h2>
        </div>
        <Route className="text-on-surface-variant" size={22} />
      </div>

      <div className="space-y-4">
        {days.length === 0 && <EmptyState text="ActivityAgent 完成后会按日期展示行程。" />}
        {days.map((day, index) => (
          <div key={`${day.date}-${index}`} className="rounded-md border border-outline-variant bg-surface-container p-4">
            <div className="mb-3 flex items-center justify-between">
              <div className="font-semibold">{day.date ?? `Day ${index + 1}`}</div>
              <span className="font-mono text-xs text-tertiary">{money(day.dayCost)}</span>
            </div>
            <div className="space-y-2">
              {(day.activities ?? []).length === 0 && <span className="text-sm text-on-surface-variant">自由安排</span>}
              {(day.activities ?? []).map((activity, activityIndex) => (
                <div key={`${activity.name}-${activityIndex}`} className="flex items-start gap-3 text-sm">
                  <Clock3 className="mt-0.5 shrink-0 text-outline" size={15} />
                  <div>
                    <div className="font-medium">{activity.name}</div>
                    <div className="text-on-surface-variant">
                      {activity.timeSlot ?? '--'} · {activity.category ?? '--'} · {money(activity.price)}
                    </div>
                  </div>
                </div>
              ))}
            </div>
          </div>
        ))}
      </div>
    </section>
  );
}

function BudgetPanel({ plan, percent }: { plan: TravelPlanState | null; percent: number }) {
  const budget = plan?.budgetBreakdown;
  return (
    <section className="rounded-lg border border-outline-variant bg-surface p-5">
      <div className="mb-4 flex items-center justify-between">
        <div className="status-label text-primary">Budget</div>
        <StatusPill status={budget?.withinBudget ? 'WITHIN' : budget ? 'OVER' : 'PENDING'} />
      </div>
      <div className="flex items-end justify-between">
        <div className="text-3xl font-bold">{budget?.total ? money(budget.total) : '--'}</div>
        <div className="pb-1 text-sm text-on-surface-variant">{budget?.budget ? money(budget.budget) : '--'}</div>
      </div>
      <div className="mt-3 h-3 overflow-hidden rounded-full bg-surface-container-high">
        <div className={`h-full ${percent > 100 ? 'bg-error' : 'bg-secondary'}`} style={{ width: `${Math.min(percent, 100)}%` }} />
      </div>
      <div className="mt-4 grid grid-cols-3 gap-2 text-center text-xs">
        <CostCell label="航班" value={budget?.flightCost} />
        <CostCell label="酒店" value={budget?.hotelCost} />
        <CostCell label="活动" value={budget?.activityCost} />
      </div>
      <div className="mt-4 space-y-2">
        {(budget?.suggestions ?? []).slice(0, 3).map((item) => (
          <div key={item} className="rounded-md bg-surface-container px-3 py-2 text-xs text-on-surface-variant">
            {item}
          </div>
        ))}
      </div>
    </section>
  );
}

function EvaluationPanel({ plan }: { plan: TravelPlanState | null }) {
  const evaluation = plan?.planEvaluation;
  return (
    <section className="rounded-lg border border-outline-variant bg-surface p-5">
      <div className="mb-4 flex items-center justify-between">
        <div className="status-label text-primary">Evaluation</div>
        <div className="text-2xl font-bold text-secondary">{evaluation?.score ?? '--'}</div>
      </div>
      <p className="text-sm leading-6 text-on-surface-variant">{evaluation?.summary ?? 'EvaluatorAgent 完成后会展示质量总结。'}</p>
      <ListBlock title="风险" items={evaluation?.risks ?? []} tone="risk" />
      <ListBlock title="建议" items={evaluation?.improvementSuggestions ?? []} />
    </section>
  );
}

function EventTimeline({
  events,
  agentRecords,
  toolRecords,
}: {
  events: PlanningProgressEvent[];
  agentRecords: AgentExecutionRecord[];
  toolRecords: ToolExecutionRecord[];
}) {
  const records = events.length > 0 ? events : [
    ...agentRecords.map((record) => ({
      eventId: record.executionId,
      taskId: '',
      type: 'AGENT',
      name: record.agentName,
      status: record.status,
      summary: record.outputSummary || record.inputSummary,
      errorMessage: record.errorMessage,
      occurredAt: record.endedAt || record.startedAt,
    })),
    ...toolRecords.map((record) => ({
      eventId: record.executionId,
      taskId: '',
      type: 'TOOL',
      name: record.toolName,
      status: record.status,
      summary: record.outputSummary || record.inputSummary,
      errorMessage: record.errorMessage,
      occurredAt: record.endedAt || record.startedAt,
    })),
  ];

  return (
    <div className="max-h-[calc(100vh-150px)] overflow-y-auto p-4 no-scrollbar">
      <AnimatePresence initial={false}>
        {records.length === 0 && <EmptyState text="SSE 事件会实时出现在这里。" />}
        {records.map((event) => (
          <motion.div
            key={event.eventId}
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            className="mb-4 flex gap-3"
          >
            <div className="pt-1">
              <StatusDot status={event.status} />
            </div>
            <div className="min-w-0 flex-1 border-b border-outline-variant pb-4">
              <div className="flex items-center justify-between gap-2">
                <div className="truncate text-sm font-semibold">{event.name}</div>
                <span className="font-mono text-[10px] text-outline">{event.type.toLowerCase()}</span>
              </div>
              <p className="mt-1 text-xs leading-5 text-on-surface-variant">{event.errorMessage || event.summary || event.status}</p>
              <div className="mt-2 font-mono text-[10px] text-outline">{formatTime(event.occurredAt)}</div>
            </div>
          </motion.div>
        ))}
      </AnimatePresence>
    </div>
  );
}

function InfoCard({ icon, title, degraded, children }: { icon: ReactNode; title: string; degraded?: boolean; children: ReactNode }) {
  return (
    <section className="rounded-lg border border-outline-variant bg-surface p-5">
      <div className="mb-4 flex items-center justify-between">
        <div className="flex items-center gap-2">
          <span className="text-primary">{icon}</span>
          <div className="status-label text-on-surface">{title}</div>
        </div>
        {degraded && <AlertTriangle className="text-tertiary" size={18} />}
      </div>
      {children}
    </section>
  );
}

function CandidateCount({ count, total }: { count: number; total?: number | null }) {
  return (
    <div className="mt-4 flex items-center justify-between border-t border-outline-variant pt-3 text-xs text-on-surface-variant">
      <span>{count} candidates</span>
      <span>{total ? money(total) : '--'} total</span>
    </div>
  );
}

function MetricCard({ icon, label, value, hint }: { icon: ReactNode; label: string; value: string; hint?: string }) {
  return (
    <div className="rounded-lg border border-outline-variant bg-surface p-4">
      <div className="mb-3 flex items-center justify-between text-on-surface-variant">
        <span className="status-label">{label}</span>
        {icon}
      </div>
      <div className="truncate text-xl font-bold">{value}</div>
      {hint && <div className="mt-1 text-xs text-outline">{hint}</div>}
    </div>
  );
}

function CostCell({ label, value }: { label: string; value?: number | null }) {
  return (
    <div className="rounded-md bg-surface-container px-2 py-3">
      <div className="status-label text-outline">{label}</div>
      <div className="mt-1 font-semibold">{money(value)}</div>
    </div>
  );
}

function ListBlock({ title, items, tone }: { title: string; items: string[]; tone?: 'risk' }) {
  if (items.length === 0) return null;
  return (
    <div className="mt-4">
      <div className="status-label mb-2 text-outline">{title}</div>
      <div className="space-y-2">
        {items.slice(0, 3).map((item) => (
          <div key={item} className={`rounded-md px-3 py-2 text-xs ${tone === 'risk' ? 'bg-error/10 text-error' : 'bg-surface-container text-on-surface-variant'}`}>
            {item}
          </div>
        ))}
      </div>
    </div>
  );
}

function EmptyState({ text }: { text: string }) {
  return (
    <div className="rounded-md border border-dashed border-outline-variant p-4 text-center text-sm text-on-surface-variant">
      {text}
    </div>
  );
}

function StatusPill({ status }: { status: string }) {
  const normalized = status.toUpperCase();
  const className =
    normalized === 'FAILED' || normalized === 'OVER'
      ? 'bg-error/10 text-error'
      : normalized === 'RUNNING' || normalized === 'SUBMITTED'
        ? 'bg-primary/10 text-primary'
        : normalized === 'DEGRADED'
          ? 'bg-tertiary/10 text-tertiary'
          : 'bg-secondary/10 text-secondary';

  return <span className={`status-label rounded-md px-2 py-1 ${className}`}>{status}</span>;
}

function StatusDot({ status }: { status: string }) {
  const normalized = status.toUpperCase();
  if (normalized === 'SUCCESS' || normalized === 'PLANNED' || normalized === 'CONNECTED') {
    return <CheckCircle2 className="text-secondary" size={17} />;
  }
  if (normalized === 'RUNNING' || normalized === 'STARTED' || normalized === 'SUBMITTED') {
    return <Loader2 className="animate-spin text-primary" size={17} />;
  }
  if (normalized === 'FAILED' || normalized === 'ERROR') {
    return <XCircle className="text-error" size={17} />;
  }
  if (normalized === 'DEGRADED') {
    return <AlertTriangle className="text-tertiary" size={17} />;
  }
  return <ServerCog className="text-outline" size={17} />;
}

function money(value?: number | null) {
  if (typeof value !== 'number') return '--';
  return new Intl.NumberFormat('zh-CN', {
    style: 'currency',
    currency: 'CNY',
    maximumFractionDigits: 0,
  }).format(value);
}

function formatTime(value?: string | null) {
  if (!value) return '--';
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  return date.toLocaleTimeString('zh-CN', { hour12: false });
}

function createMessageId(prefix: string) {
  return `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2)}`;
}

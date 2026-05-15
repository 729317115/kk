import type { ChatPlanResponse, PlanningProgressEvent, PlanningTask } from './types';

const API_BASE_URL = (import.meta.env.VITE_API_BASE_URL || '').replace(/\/$/, '');

export type ChatSubmission = ChatPlanResponse | PlanningTask;

export async function submitChatTask(message: string, sessionId?: string): Promise<ChatSubmission> {
  const headers: Record<string, string> = {
    'Content-Type': 'text/plain; charset=utf-8',
  };

  if (sessionId) {
    headers['X-Session-Id'] = sessionId;
  }

  const response = await fetch(`${API_BASE_URL}/api/chat/async`, {
    method: 'POST',
    headers,
    body: message,
  });

  if (!response.ok) {
    throw new Error(await readError(response, 'Failed to submit planning task'));
  }

  return response.json();
}

export async function fetchTask(taskId: string): Promise<PlanningTask> {
  const response = await fetch(`${API_BASE_URL}/api/tasks/${encodeURIComponent(taskId)}`);

  if (!response.ok) {
    throw new Error(await readError(response, 'Failed to fetch planning task'));
  }

  return response.json();
}

export async function fetchTaskHistory(taskId: string): Promise<PlanningProgressEvent[]> {
  const response = await fetch(`${API_BASE_URL}/api/tasks/${encodeURIComponent(taskId)}/events/history`);

  if (!response.ok) {
    throw new Error(await readError(response, 'Failed to fetch task event history'));
  }

  return response.json();
}

export function createTaskEventSource(taskId: string): EventSource {
  return new EventSource(`${API_BASE_URL}/api/tasks/${encodeURIComponent(taskId)}/events`);
}

async function readError(response: Response, fallback: string): Promise<string> {
  const text = await response.text().catch(() => '');
  return text ? `${fallback}: ${text}` : `${fallback}: HTTP ${response.status}`;
}

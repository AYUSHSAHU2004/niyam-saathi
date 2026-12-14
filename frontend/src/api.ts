export type Word = "ok" | "down";

/** Health in docs/api/orchestrator.yaml */
export interface Health {
  status: Word;
  database: Word;
  aiService: Word;
}

export async function getHealth(): Promise<Health> {
  const response = await fetch("/api/health");
  // 503 still has a body that says what is down
  if (!response.ok && response.status !== 503) {
    throw new Error(`The orchestrator answered ${response.status}`);
  }
  return response.json();
}

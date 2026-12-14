import { useEffect, useState } from "react";
import { getHealth, type Word } from "./api";

type Shown = Word | "checking";

function Service({ name, state }: { name: string; state: Shown }) {
  return (
    <li>
      <span>{name}</span>
      <strong className={state}>{state}</strong>
    </li>
  );
}

export default function App() {
  const [orchestrator, setOrchestrator] = useState<Shown>("checking");
  const [database, setDatabase] = useState<Shown>("checking");
  const [aiService, setAiService] = useState<Shown>("checking");

  useEffect(() => {
    getHealth()
      .then((health) => {
        setOrchestrator("ok");
        setDatabase(health.database);
        setAiService(health.aiService);
      })
      .catch(() => {
        setOrchestrator("down");
        setDatabase("down");
        setAiService("down");
      });
  }, []);

  return (
    <main>
      <h1>Niyam Saathi</h1>
      <p>A guide to the right FSSAI registration or licence for a fictional food business. Nothing is ever submitted.</p>
      <h2>Service status</h2>
      <ul>
        <Service name="Orchestrator" state={orchestrator} />
        <Service name="Database" state={database} />
        <Service name="AI service" state={aiService} />
      </ul>
    </main>
  );
}

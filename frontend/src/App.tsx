import { useEffect, useState, type FormEvent } from 'react';
import { Code2, Cpu, FileCode, Play, Plus, Terminal, Wrench } from 'lucide-react';

interface CodeUnit {
  filePath: string;
  symbolName: string;
  unitType: string;
  startLine: number;
  endLine: number;
  score: number;
  preview: string;
}

interface AgentTrace {
  step: number;
  phase: string;
  toolName: string;
  detail: string;
}

interface AskResponse {
  sessionId: string;
  answer: string;
  providerUsed: string;
  stepsUsed: number;
  traces: AgentTrace[];
  referencedSymbols: CodeUnit[];
}

interface McpTool {
  name: string;
  description: string;
}

export default function App() {
  const [symbols, setSymbols] = useState<CodeUnit[]>([]);
  const [tools, setTools] = useState<McpTool[]>([]);
  const [question, setQuestion] = useState('');
  const [sessionId, setSessionId] = useState<string | undefined>();
  const [result, setResult] = useState<AskResponse | null>(null);
  const [mcpOutput, setMcpOutput] = useState<string>('');
  const [filePath, setFilePath] = useState('');
  const [fileCode, setFileCode] = useState('');
  const [showIndexModal, setShowIndexModal] = useState(false);

  const loadWorkspace = async () => {
    const syms = await fetch('/api/dev/symbols').then((r) => r.json());
    setSymbols(syms);
    const rpc = await fetch('/mcp', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ jsonrpc: '2.0', id: 1, method: 'tools/list', params: {} }),
    }).then((r) => r.json());
    setTools(rpc.result?.tools ?? []);
  };

  useEffect(() => {
    loadWorkspace().catch(() => {});
  }, []);

  const askAssistant = async (e: FormEvent) => {
    e.preventDefault();
    if (!question.trim()) return;
    const res = await fetch('/api/dev/ask', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ sessionId, question, provider: 'AUTO' }),
    }).then((r) => r.json());
    setSessionId(res.sessionId);
    setResult(res);
  };

  const runMcpTool = async (name: string) => {
    const args =
      name === 'search_code'
        ? { query: 'Outbox idempotency' }
        : name === 'read_symbol'
        ? { symbol: 'TransferService' }
        : {};
    const rpc = await fetch('/mcp', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({
        jsonrpc: '2.0',
        id: Date.now(),
        method: 'tools/call',
        params: { name, arguments: args },
      }),
    }).then((r) => r.json());
    setMcpOutput(JSON.stringify(rpc, null, 2));
  };

  const indexNewFile = async (e: FormEvent) => {
    e.preventDefault();
    await fetch('/api/dev/index', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ filePath, content: fileCode }),
    });
    setFilePath('');
    setFileCode('');
    setShowIndexModal(false);
    await loadWorkspace();
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex flex-col">
      <header className="border-b border-slate-800 bg-slate-900/80 px-5 py-3 flex items-center justify-between">
        <div className="flex items-center gap-3">
          <div className="h-9 w-9 rounded-xl bg-cyan-600/20 border border-cyan-500/40 flex items-center justify-center text-cyan-400">
            <Code2 className="h-5 w-5" />
          </div>
          <div>
            <h1 className="text-sm font-bold text-white">AI Developer Assistant & MCP Server</h1>
            <p className="text-xs text-slate-400">
              AST-Boundary Chunking + Bounded Tool-Calling Loop + JSON-RPC 2.0 MCP Endpoint (`/mcp`)
            </p>
          </div>
        </div>
        <button
          type="button"
          onClick={() => setShowIndexModal(true)}
          className="rounded-lg border border-slate-700 bg-slate-800 px-3 py-1.5 text-xs font-medium text-slate-200 hover:border-cyan-500 flex items-center gap-1.5"
        >
          <Plus className="h-3.5 w-3.5" /> Index Java / MD File
        </button>
      </header>

      <div className="flex-1 grid grid-cols-1 lg:grid-cols-12">
        {/* Left: AST-Indexed Symbols */}
        <aside className="lg:col-span-3 border-r border-slate-800 bg-slate-900/40 p-4 space-y-3">
          <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-400 flex items-center gap-1.5">
            <FileCode className="h-3.5 w-3.5 text-cyan-400" />
            Indexed Symbols ({symbols.length})
          </h2>
          <div className="space-y-2 max-h-[78vh] overflow-y-auto">
            {symbols.map((s) => (
              <div key={`${s.filePath}-${s.symbolName}-${s.startLine}`} className="rounded-xl border border-slate-800 bg-slate-950 p-3 text-xs">
                <div className="font-semibold text-cyan-300">{s.symbolName}</div>
                <div className="font-mono text-[11px] text-slate-400 mt-0.5">
                  {s.filePath} · L{s.startLine}-{s.endLine} ({s.unitType})
                </div>
              </div>
            ))}
          </div>
        </aside>

        {/* Center: Bounded Agent Reasoning */}
        <main className="lg:col-span-5 p-5 flex flex-col justify-between">
          <div className="space-y-4 overflow-y-auto max-h-[72vh]">
            <div className="flex flex-wrap gap-2">
              {[
                'How does TransferService prevent deadlocks?',
                'Explain the PaymentSagaService state machine and DLQ handling.',
              ].map((q) => (
                <button
                  key={q}
                  type="button"
                  onClick={() => setQuestion(q)}
                  className="rounded-lg border border-slate-700 bg-slate-900 px-3 py-1.5 text-xs text-slate-300 hover:border-cyan-500"
                >
                  {q}
                </button>
              ))}
            </div>

            {result && (
              <div className="space-y-4">
                <div className="rounded-xl border border-slate-800 bg-slate-900 p-4 text-xs space-y-2">
                  <div className="flex items-center justify-between text-slate-400 font-mono">
                    <span className="flex items-center gap-1.5 text-cyan-300 font-semibold">
                      <Cpu className="h-3.5 w-3.5" /> {result.providerUsed}
                    </span>
                    <span>Steps: {result.stepsUsed}</span>
                  </div>
                  <pre className="whitespace-pre-wrap font-sans text-slate-200 leading-relaxed text-xs sm:text-sm">
                    {result.answer}
                  </pre>
                </div>

                <div className="rounded-xl border border-slate-800 bg-slate-950 p-4">
                  <h3 className="text-xs font-semibold uppercase tracking-wider text-slate-400 mb-2">
                    Bounded Agent Execution Trace
                  </h3>
                  <div className="space-y-2">
                    {result.traces.map((t, i) => (
                      <div key={i} className="text-xs font-mono border-l-2 border-cyan-500/60 pl-3 py-0.5">
                        <span className="text-cyan-400">[{t.step}] {t.phase}</span> ·{' '}
                        <span className="text-violet-300">{t.toolName}</span> —{' '}
                        <span className="text-slate-300">{t.detail}</span>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
            )}
          </div>

          <form onSubmit={askAssistant} className="mt-4 flex gap-2 border-t border-slate-800 pt-4">
            <input
              value={question}
              onChange={(e) => setQuestion(e.target.value)}
              placeholder="Ask about indexed Java classes, methods, or architecture docs..."
              className="flex-1 rounded-xl border border-slate-700 bg-slate-900 px-4 py-2 text-sm text-white"
            />
            <button
              type="submit"
              className="rounded-xl bg-cyan-600 px-4 py-2 text-xs font-semibold text-white hover:bg-cyan-500"
            >
              Run Agent
            </button>
          </form>
        </main>

        {/* Right: MCP JSON-RPC Inspector */}
        <aside className="lg:col-span-4 border-l border-slate-800 bg-slate-900/40 p-4 space-y-4">
          <h2 className="text-xs font-semibold uppercase tracking-wider text-slate-400 flex items-center gap-1.5">
            <Wrench className="h-3.5 w-3.5 text-violet-400" />
            MCP Tool Registry (`POST /mcp`)
          </h2>
          <div className="space-y-2">
            {tools.map((t) => (
              <div key={t.name} className="rounded-xl border border-slate-800 bg-slate-950 p-3 text-xs flex items-start justify-between gap-2">
                <div>
                  <div className="font-mono font-semibold text-violet-300">{t.name}</div>
                  <p className="text-slate-400 mt-0.5">{t.description}</p>
                </div>
                <button
                  type="button"
                  onClick={() => runMcpTool(t.name)}
                  className="shrink-0 rounded-lg border border-slate-700 bg-slate-900 px-2.5 py-1 text-[11px] hover:border-violet-400 flex items-center gap-1"
                >
                  <Play className="h-3 w-3" /> Call
                </button>
              </div>
            ))}
          </div>
          {mcpOutput && (
            <div className="rounded-xl border border-slate-800 bg-slate-950 p-3">
              <div className="flex items-center gap-1.5 text-[11px] font-mono text-slate-400 mb-2">
                <Terminal className="h-3.5 w-3.5" /> JSON-RPC 2.0 Response
              </div>
              <pre className="text-[11px] font-mono text-emerald-300 overflow-x-auto max-h-64">
                {mcpOutput}
              </pre>
            </div>
          )}
        </aside>
      </div>

      {showIndexModal && (
        <div className="fixed inset-0 bg-black/70 flex items-center justify-center p-4 z-50">
          <form onSubmit={indexNewFile} className="w-full max-w-lg rounded-2xl border border-slate-700 bg-slate-900 p-5 space-y-3">
            <h3 className="text-sm font-semibold text-white">Index Java or Markdown File</h3>
            <input
              value={filePath}
              onChange={(e) => setFilePath(e.target.value)}
              placeholder="e.g., gateway/service/RateLimiter.java"
              className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-xs text-white"
              required
            />
            <textarea
              rows={7}
              value={fileCode}
              onChange={(e) => setFileCode(e.target.value)}
              placeholder="Paste Java class or Markdown specification..."
              className="w-full rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-xs font-mono text-white"
              required
            />
            <div className="flex justify-end gap-2">
              <button type="button" onClick={() => setShowIndexModal(false)} className="rounded-lg border border-slate-700 px-3 py-1.5 text-xs">
                Cancel
              </button>
              <button type="submit" className="rounded-lg bg-cyan-600 px-4 py-1.5 text-xs font-semibold text-white">
                Parse & Index
              </button>
            </div>
          </form>
        </div>
      )}
    </div>
  );
}

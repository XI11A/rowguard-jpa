import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import { App } from './App';
import { loadReportData } from './dataLoader';
import './styles.css';

async function bootstrap(): Promise<void> {
  const rootEl = document.getElementById('root');
  if (!rootEl) {
    return;
  }

  try {
    const data = await loadReportData();
    createRoot(rootEl).render(
      <StrictMode>
        <App data={data} />
      </StrictMode>,
    );
  } catch (err) {
    const message = err instanceof Error ? err.message : 'Unable to parse report payload.';
    rootEl.textContent = `Failed to load rowguard-jpa report: ${message}`;
  }
}

if (document.readyState === 'loading') {
  document.addEventListener('DOMContentLoaded', () => {
    void bootstrap();
  });
} else {
  void bootstrap();
}

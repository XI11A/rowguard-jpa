import { ConfigBuilder } from '../ConfigBuilder'

export function GeneratorSection() {
  return (
    <div className="space-y-8">
      <header className="border-b border-slate-200 pb-6 dark:border-slate-800">
        <p className="mb-1 text-xs font-semibold uppercase tracking-widest text-teal-700 dark:text-teal-400">
          Interactive Tool
        </p>
        <h1 className="text-3xl font-bold tracking-tight text-slate-900 dark:text-slate-50">
          CLI, Config, Maven &amp; Spring Generator
        </h1>
        <p className="mt-2 text-base text-slate-600 dark:text-slate-300">
          Configure your database dialect, rule selection, exclusions, and incremental watermark
          options below to generate valid, copy-ready setup snippets.
        </p>
      </header>

      <section id="gen-tool" className="scroll-mt-20">
        <ConfigBuilder />
      </section>
    </div>
  )
}

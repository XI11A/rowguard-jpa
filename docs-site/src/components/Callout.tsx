import { AlertTriangle, Info, Lightbulb, ShieldAlert } from 'lucide-react'
import type { ReactNode } from 'react'

type CalloutKind = 'note' | 'tip' | 'warning' | 'danger'

interface CalloutProps {
  kind?: CalloutKind
  title: string
  children: ReactNode
}

const STYLES: Record<
  CalloutKind,
  { border: string; bg: string; titleColor: string; Icon: typeof Info }
> = {
  note: {
    border: 'border-l-sky-600 dark:border-l-sky-400',
    bg: 'bg-sky-50/70 border-sky-200/80 dark:bg-sky-950/30 dark:border-sky-900/60',
    titleColor: 'text-sky-900 dark:text-sky-200',
    Icon: Info,
  },
  tip: {
    border: 'border-l-teal-600 dark:border-l-teal-400',
    bg: 'bg-teal-50/70 border-teal-200/80 dark:bg-teal-950/30 dark:border-teal-900/60',
    titleColor: 'text-teal-900 dark:text-teal-200',
    Icon: Lightbulb,
  },
  warning: {
    border: 'border-l-amber-600 dark:border-l-amber-400',
    bg: 'bg-amber-50/70 border-amber-200/80 dark:bg-amber-950/30 dark:border-amber-900/60',
    titleColor: 'text-amber-900 dark:text-amber-200',
    Icon: AlertTriangle,
  },
  danger: {
    border: 'border-l-rose-600 dark:border-l-rose-400',
    bg: 'bg-rose-50/70 border-rose-200/80 dark:bg-rose-950/30 dark:border-rose-900/60',
    titleColor: 'text-rose-900 dark:text-rose-200',
    Icon: ShieldAlert,
  },
}

export function Callout({ kind = 'note', title, children }: CalloutProps) {
  const { border, bg, titleColor, Icon } = STYLES[kind]
  return (
    <aside className={`my-5 rounded-lg border border-l-4 px-4 py-3.5 text-sm ${bg} ${border}`}>
      <div className={`mb-1 flex items-center gap-2 font-semibold ${titleColor}`}>
        <Icon className="h-4 w-4 shrink-0" />
        <span>{title}</span>
      </div>
      <div className="leading-relaxed text-slate-700 dark:text-slate-300">{children}</div>
    </aside>
  )
}

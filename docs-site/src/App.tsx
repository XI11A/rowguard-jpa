import {
  ChevronLeft,
  ChevronRight,
  ExternalLink,
  Menu,
  Moon,
  Search,
  Sun,
  X,
} from 'lucide-react'
import { useCallback, useEffect, useMemo, useState, useSyncExternalStore } from 'react'
import { SearchModal } from './components/SearchModal'
import { AdvancedWorkflowsSection } from './components/sections/AdvancedWorkflowsSection'
import { CliReferenceSection } from './components/sections/CliReferenceSection'
import { ConfigReferenceSection } from './components/sections/ConfigReferenceSection'
import { DatabasesSection } from './components/sections/DatabasesSection'
import { GeneratorSection } from './components/sections/GeneratorSection'
import { InstallationSection } from './components/sections/InstallationSection'
import { JavaIntegrationsSection } from './components/sections/JavaIntegrationsSection'
import { OverviewSection } from './components/sections/OverviewSection'
import { QuickStartSection } from './components/sections/QuickStartSection'
import { RulesSection } from './components/sections/RulesSection'
import { SecuritySection } from './components/sections/SecuritySection'
import { WorkaroundsSection } from './components/sections/WorkaroundsSection'
import {
  ALL_NAV_ITEMS,
  BASE_PATH,
  NAV_GROUPS,
  pathToSection,
  sectionToUrl,
  type SectionId,
} from './data/navigation'

export interface AppProps {
  initialSection?: SectionId
}

function subscribeTheme(callback: () => void) {
  window.addEventListener('rg-theme-change', callback)
  return () => window.removeEventListener('rg-theme-change', callback)
}

function getThemeSnapshot() {
  return document.documentElement.classList.contains('dark')
}

function getServerThemeSnapshot() {
  return false
}

export function App({ initialSection = 'overview' }: AppProps) {
  const [section, setSection] = useState<SectionId>(initialSection)
  const [mobileMenuOpen, setMobileMenuOpen] = useState(false)
  const [searchOpen, setSearchOpen] = useState(false)
  const isDark = useSyncExternalStore(subscribeTheme, getThemeSnapshot, getServerThemeSnapshot)

  const toggleTheme = () => {
    const next = !isDark
    document.documentElement.classList.toggle('dark', next)
    try {
      localStorage.setItem('rg-docs-theme', next ? 'dark' : 'light')
    } catch {
      // Ignore storage errors in restricted environments
    }
    window.dispatchEvent(new Event('rg-theme-change'))
  }

  const navigate = useCallback((nextSection: SectionId, anchor?: string) => {
    setSection(nextSection)
    setMobileMenuOpen(false)
    const targetUrl = sectionToUrl(nextSection, anchor)
    if (window.location.pathname + window.location.hash !== targetUrl) {
      window.history.pushState({ section: nextSection }, '', targetUrl)
    }
    const currentItem = ALL_NAV_ITEMS.find((item) => item.id === nextSection)
    if (currentItem) {
      document.title = `${currentItem.title} — rowguard-jpa Documentation`
    }
    window.requestAnimationFrame(() => {
      if (anchor) {
        const el = document.getElementById(anchor)
        if (el) {
          el.scrollIntoView({ behavior: 'smooth', block: 'start' })
          return
        }
      }
      window.scrollTo({ top: 0, behavior: 'smooth' })
    })
  }, [])

  useEffect(() => {
    const onPopState = () => {
      setSection(pathToSection(window.location.pathname))
    }
    window.addEventListener('popstate', onPopState)
    return () => window.removeEventListener('popstate', onPopState)
  }, [])

  useEffect(() => {
    const onKeyDown = (e: KeyboardEvent) => {
      if ((e.metaKey || e.ctrlKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault()
        setSearchOpen((prev) => !prev)
      } else if (
        e.key === '/' &&
        !searchOpen &&
        document.activeElement?.tagName !== 'INPUT' &&
        document.activeElement?.tagName !== 'TEXTAREA' &&
        document.activeElement?.tagName !== 'SELECT'
      ) {
        e.preventDefault()
        setSearchOpen(true)
      }
    }
    window.addEventListener('keydown', onKeyDown)
    return () => window.removeEventListener('keydown', onKeyDown)
  }, [searchOpen])

  const activeIndex = useMemo(
    () => ALL_NAV_ITEMS.findIndex((item) => item.id === section),
    [section],
  )
  const activeItem = ALL_NAV_ITEMS[activeIndex] ?? ALL_NAV_ITEMS[0]
  const prevItem = activeIndex > 0 ? ALL_NAV_ITEMS[activeIndex - 1] : null
  const nextItem = activeIndex < ALL_NAV_ITEMS.length - 1 ? ALL_NAV_ITEMS[activeIndex + 1] : null

  const renderSection = () => {
    switch (section) {
      case 'overview':
        return <OverviewSection onNavigate={navigate} />
      case 'installation':
        return <InstallationSection />
      case 'quickstart':
        return <QuickStartSection />
      case 'databases':
        return <DatabasesSection />
      case 'rules':
        return <RulesSection />
      case 'cli':
        return <CliReferenceSection />
      case 'configuration':
        return <ConfigReferenceSection />
      case 'integrations':
        return <JavaIntegrationsSection />
      case 'workflows':
        return <AdvancedWorkflowsSection />
      case 'workarounds':
        return <WorkaroundsSection />
      case 'security':
        return <SecuritySection />
      case 'generator':
        return <GeneratorSection />
    }
  }

  return (
    <div className="min-h-screen bg-[#fbfcfd] text-slate-800 dark:bg-[#0b0f14] dark:text-slate-200">
      {/* Top Navbar */}
      <header className="sticky top-0 z-40 border-b border-slate-200/90 bg-white/90 backdrop-blur-md dark:border-slate-800/90 dark:bg-[#0b0f14]/90">
        <div className="mx-auto flex h-14 max-w-[1440px] items-center justify-between gap-3 px-4 sm:px-6">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileMenuOpen((v) => !v)}
              aria-label="Toggle navigation menu"
              className="rounded-md p-1.5 text-slate-600 hover:bg-slate-100 lg:hidden dark:text-slate-300 dark:hover:bg-slate-800"
            >
              {mobileMenuOpen ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
            </button>

            <a
              href={sectionToUrl('overview')}
              onClick={(e) => {
                e.preventDefault()
                navigate('overview')
              }}
              className="flex items-center gap-2.5 text-slate-900 dark:text-slate-50"
            >
              <img
                src={`${BASE_PATH}/logo-mark.svg`}
                alt=""
                aria-hidden="true"
                width={28}
                height={28}
                className="h-7 w-7 shrink-0"
              />
              <span className="font-mono text-sm font-bold tracking-tight">rowguard-jpa</span>
              <span className="hidden rounded border border-slate-200 bg-slate-100 px-1.5 py-0.5 font-mono text-[11px] font-medium text-slate-600 sm:inline-block dark:border-slate-700 dark:bg-slate-800 dark:text-slate-300">
                v2.0.0
              </span>
            </a>
          </div>

          <div className="flex items-center gap-2">
            <button
              type="button"
              onClick={() => setSearchOpen(true)}
              className="flex items-center gap-2 rounded-lg border border-slate-200 bg-slate-50 px-3 py-1.5 text-xs text-slate-500 transition hover:border-slate-300 hover:bg-white sm:w-64 sm:justify-between dark:border-slate-800 dark:bg-slate-900 dark:text-slate-400 dark:hover:border-slate-700"
            >
              <span className="inline-flex items-center gap-2">
                <Search className="h-3.5 w-3.5" />
                <span>Search docs...</span>
              </span>
              <kbd className="hidden rounded border border-slate-300 bg-white px-1.5 py-0.5 font-mono text-[10px] text-slate-500 sm:inline-block dark:border-slate-700 dark:bg-slate-800 dark:text-slate-400">
                ⌘K
              </kbd>
            </button>

            <button
              type="button"
              onClick={toggleTheme}
              aria-label="Toggle color theme"
              className="rounded-lg border border-slate-200 p-1.5 text-slate-600 transition hover:bg-slate-100 dark:border-slate-800 dark:text-slate-300 dark:hover:bg-slate-800"
            >
              {isDark ? <Sun className="h-4 w-4" /> : <Moon className="h-4 w-4" />}
            </button>

            <a
              href="https://github.com/xi11a/rowguard-jpa"
              target="_blank"
              rel="noreferrer"
              className="hidden items-center gap-1 rounded-lg border border-slate-200 px-3 py-1.5 text-xs font-medium text-slate-700 transition hover:bg-slate-100 sm:inline-flex dark:border-slate-800 dark:text-slate-200 dark:hover:bg-slate-800"
            >
              <span>GitHub</span>
              <ExternalLink className="h-3 w-3 text-slate-400" />
            </a>
          </div>
        </div>
      </header>

      {/* Main Layout */}
      <div className="mx-auto flex max-w-[1440px]">
        {/* Mobile Sidebar Drawer */}
        {mobileMenuOpen && (
          <div
            className="fixed inset-0 z-30 bg-slate-950/50 lg:hidden"
            onClick={() => setMobileMenuOpen(false)}
          >
            <nav
              aria-label="Mobile navigation"
              onClick={(e) => e.stopPropagation()}
              className="h-full w-72 overflow-y-auto border-r border-slate-200 bg-white px-4 py-6 dark:border-slate-800 dark:bg-[#0b0f14]"
            >
              {NAV_GROUPS.map((group) => (
                <div key={group.label} className="mb-6">
                  <div className="mb-2 px-2 text-[11px] font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500">
                    {group.label}
                  </div>
                  <ul className="space-y-0.5">
                    {group.items.map((item) => {
                      const active = item.id === section
                      return (
                        <li key={item.id}>
                          <a
                            href={sectionToUrl(item.id)}
                            onClick={(e) => {
                              e.preventDefault()
                              navigate(item.id)
                            }}
                            className={`block rounded-md px-2.5 py-1.5 text-sm transition ${
                              active
                                ? 'bg-teal-50 font-semibold text-teal-800 dark:bg-teal-950/60 dark:text-teal-300'
                                : 'text-slate-600 hover:bg-slate-100 dark:text-slate-300 dark:hover:bg-slate-800/70'
                            }`}
                          >
                            {item.title}
                          </a>
                        </li>
                      )
                    })}
                  </ul>
                </div>
              ))}
            </nav>
          </div>
        )}

        {/* Desktop Left Sidebar */}
        <aside className="hidden w-64 shrink-0 border-r border-slate-200/80 lg:block dark:border-slate-800/80">
          <nav
            aria-label="Documentation navigation"
            className="sticky top-14 max-h-[calc(100vh-3.5rem)] overflow-y-auto px-4 py-6"
          >
            {NAV_GROUPS.map((group) => (
              <div key={group.label} className="mb-6">
                <div className="mb-2 px-2.5 text-[11px] font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500">
                  {group.label}
                </div>
                <ul className="space-y-0.5">
                  {group.items.map((item) => {
                    const active = item.id === section
                    return (
                      <li key={item.id}>
                        <a
                          href={sectionToUrl(item.id)}
                          onClick={(e) => {
                            e.preventDefault()
                            navigate(item.id)
                          }}
                          className={`block rounded-md px-2.5 py-1.5 text-[13px] transition ${
                            active
                              ? 'bg-teal-50 font-semibold text-teal-800 dark:bg-teal-950/60 dark:text-teal-300'
                              : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900 dark:text-slate-400 dark:hover:bg-slate-800/60 dark:hover:text-slate-100'
                          }`}
                        >
                          {item.title}
                        </a>
                      </li>
                    )
                  })}
                </ul>
              </div>
            ))}
          </nav>
        </aside>

        {/* Main Content */}
        <main className="min-w-0 flex-1 px-4 py-8 sm:px-8 lg:px-12">
          <div className="mx-auto max-w-4xl">
            {renderSection()}

            {/* Previous / Next Navigation */}
            <div className="mt-14 grid grid-cols-1 gap-4 border-t border-slate-200 pt-8 sm:grid-cols-2 dark:border-slate-800">
              {prevItem ? (
                <a
                  href={sectionToUrl(prevItem.id)}
                  onClick={(e) => {
                    e.preventDefault()
                    navigate(prevItem.id)
                  }}
                  className="group flex items-center gap-3 rounded-lg border border-slate-200 p-4 text-left transition hover:border-teal-600 dark:border-slate-800 dark:hover:border-teal-400"
                >
                  <ChevronLeft className="h-4 w-4 text-slate-400 group-hover:text-teal-600 dark:group-hover:text-teal-400" />
                  <div>
                    <div className="text-[11px] uppercase tracking-wider text-slate-400">
                      Previous
                    </div>
                    <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                      {prevItem.title}
                    </div>
                  </div>
                </a>
              ) : (
                <div />
              )}

              {nextItem && (
                <a
                  href={sectionToUrl(nextItem.id)}
                  onClick={(e) => {
                    e.preventDefault()
                    navigate(nextItem.id)
                  }}
                  className="group flex items-center justify-end gap-3 rounded-lg border border-slate-200 p-4 text-right transition hover:border-teal-600 dark:border-slate-800 dark:hover:border-teal-400"
                >
                  <div>
                    <div className="text-[11px] uppercase tracking-wider text-slate-400">Next</div>
                    <div className="text-sm font-semibold text-slate-900 dark:text-slate-100">
                      {nextItem.title}
                    </div>
                  </div>
                  <ChevronRight className="h-4 w-4 text-slate-400 group-hover:text-teal-600 dark:group-hover:text-teal-400" />
                </a>
              )}
            </div>

            {/* Footer */}
            <footer className="mt-10 border-t border-slate-200 pt-6 pb-8 text-xs text-slate-500 dark:border-slate-800 dark:text-slate-400">
              <div className="flex flex-col items-start justify-between gap-2 sm:flex-row sm:items-center">
                <p>
                  <strong className="text-slate-700 dark:text-slate-200">rowguard-jpa v2.0.0</strong>{' '}
                  · Apache License 2.0 · Author:{' '}
                  <a
                    href="https://github.com/XI11A"
                    target="_blank"
                    rel="noreferrer"
                    className="font-medium text-teal-700 hover:underline dark:text-teal-300"
                  >
                    Nivash Chandran (@XI11A)
                  </a>
                </p>
                <div className="flex items-center gap-4">
                  <a
                    href="https://nivash.eu.org"
                    target="_blank"
                    rel="noreferrer"
                    className="hover:underline"
                  >
                    nivash.eu.org
                  </a>
                  <a
                    href="https://github.com/xi11a/rowguard-jpa/releases"
                    target="_blank"
                    rel="noreferrer"
                    className="hover:underline"
                  >
                    Releases
                  </a>
                </div>
              </div>
              <img
                referrerPolicy="no-referrer-when-downgrade"
                src="https://static.scarf.sh/a.png?x-pxid=9d09edf4-f31f-40f5-82fa-85b6a474c8b6"
                alt=""
                aria-hidden="true"
                width={1}
                height={1}
                className="pointer-events-none h-px w-px opacity-0"
              />
            </footer>
          </div>
        </main>

        {/* Right In-Page Anchor Rail */}
        <aside className="hidden w-56 shrink-0 xl:block">
          <div className="sticky top-14 px-4 py-8">
            <div className="mb-3 text-[11px] font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500">
              On this page
            </div>
            <ul className="space-y-2 border-l border-slate-200 pl-3 text-xs dark:border-slate-800">
              {activeItem.headings.map((h) => (
                <li key={h.id}>
                  <a
                    href={`#${h.id}`}
                    className="block text-slate-600 transition hover:text-teal-700 dark:text-slate-400 dark:hover:text-teal-300"
                  >
                    {h.label}
                  </a>
                </li>
              ))}
            </ul>
          </div>
        </aside>
      </div>

      {searchOpen && (
        <SearchModal open={searchOpen} onClose={() => setSearchOpen(false)} onNavigate={navigate} />
      )}
    </div>
  )
}

export default App

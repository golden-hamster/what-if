import { lazy, Suspense, useEffect, useState } from 'react'
import { useQuery } from '@tanstack/react-query'
import {
  getAiReportSourceContent,
  type AiReportCitationResponse,
} from '../api/simulationApi'

export interface AiReportSourcesProps {
  citations?: AiReportCitationResponse[]
  simulationId: number
}

type DisplayableSource =
  | { citation: AiReportCitationResponse; kind: 'content' }
  | { citation: AiReportCitationResponse; kind: 'external'; sourceUrl: string }

const MarkdownDocument = lazy(() =>
  import('./MarkdownDocument').then((module) => ({ default: module.MarkdownDocument })),
)

export function AiReportSources({ citations = [], simulationId }: AiReportSourcesProps) {
  const [selectedCitation, setSelectedCitation] = useState<AiReportCitationResponse | null>(null)
  const sources = getDisplayableSources(citations)
  const sourceContentQuery = useQuery({
    enabled: selectedCitation !== null,
    queryFn: () => getAiReportSourceContent(simulationId, selectedCitation?.fileId ?? ''),
    queryKey: [
      'simulation',
      simulationId,
      'ai-report',
      'citation-content',
      selectedCitation?.fileId ?? null,
    ],
    retry: false,
  })

  useEffect(() => {
    if (selectedCitation === null) return

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape') setSelectedCitation(null)
    }
    window.addEventListener('keydown', handleKeyDown)
    return () => window.removeEventListener('keydown', handleKeyDown)
  }, [selectedCitation])

  if (sources.length === 0) return null

  return (
    <>
      <section className="ai-report-sources" aria-labelledby="ai-report-sources-title">
        <div className="ai-report-sources-header">
          <h5 id="ai-report-sources-title">참고 근거</h5>
          <span>{sources.length}개</span>
        </div>
        <ul>
          {sources.map((source) => {
            const sourceTitle = getSourceTitle(source.citation)
            return (
              <li key={source.citation.fileId}>
                <div className="ai-report-source-copy">
                  <strong>{sourceTitle}</strong>
                  <span>{getSourceMeta(source.citation)}</span>
                </div>
                {source.kind === 'external' ? (
                  <a
                    aria-label={`${sourceTitle} 원문 보기 (새 탭)`}
                    href={source.sourceUrl}
                    rel="noopener noreferrer"
                    target="_blank"
                  >
                    원문 보기
                    <span aria-hidden="true">↗</span>
                  </a>
                ) : (
                  <button onClick={() => setSelectedCitation(source.citation)} type="button">
                    문서 보기
                  </button>
                )}
              </li>
            )
          })}
        </ul>
      </section>

      {selectedCitation !== null ? (
        <div
          className="ai-source-modal-backdrop"
          onMouseDown={(event) => {
            if (event.target === event.currentTarget) setSelectedCitation(null)
          }}
          role="presentation"
        >
          <section
            aria-labelledby="ai-source-modal-title"
            aria-modal="true"
            className="ai-source-modal"
            role="dialog"
          >
            <header>
              <div>
                <span className="label">Reference Document</span>
                <h3 id="ai-source-modal-title">{getSourceTitle(selectedCitation)}</h3>
              </div>
              <button
                aria-label="참고 문서 닫기"
                autoFocus
                onClick={() => setSelectedCitation(null)}
                type="button"
              >
                ×
              </button>
            </header>
            <div className="ai-source-modal-content">
              {sourceContentQuery.isLoading ? <p>문서를 불러오는 중입니다.</p> : null}
              {sourceContentQuery.isError ? (
                <p className="ai-report-error" role="alert">
                  {sourceContentQuery.error.message}
                </p>
              ) : null}
              {sourceContentQuery.data !== undefined ? (
                <Suspense fallback={<p>문서를 표시하는 중입니다.</p>}>
                  <MarkdownDocument content={sourceContentQuery.data.content} />
                </Suspense>
              ) : null}
            </div>
          </section>
        </div>
      ) : null}
    </>
  )
}

function getDisplayableSources(citations: AiReportCitationResponse[]): DisplayableSource[] {
  return citations.flatMap<DisplayableSource>((citation) => {
    if (citation.documentType?.trim().toLowerCase() === 'internal') return []

    const sourceUrl = getSafeExternalUrl(citation.sourceUrl)
    if (sourceUrl !== null) return [{ citation, kind: 'external', sourceUrl }]
    return citation.contentAvailable ? [{ citation, kind: 'content' }] : []
  })
}

function getSafeExternalUrl(value: string | null): string | null {
  if (value === null || value.length === 0) return null

  try {
    const url = new URL(value)
    if (url.protocol !== 'http:' && url.protocol !== 'https:') return null
    if (isWhatIfRepositoryUrl(url)) {
      return null
    }
    return url.toString()
  } catch {
    return null
  }
}

function isWhatIfRepositoryUrl(url: URL): boolean {
  const hostname = url.hostname.toLowerCase()
  const pathname = url.pathname.toLowerCase()
  const githubHost = hostname === 'github.com' || hostname.endsWith('.github.com')
  const repositoryPath = '/golden-hamster/whatif'
  return githubHost && (pathname === repositoryPath || pathname.startsWith(`${repositoryPath}/`))
}

function getSourceTitle(citation: AiReportCitationResponse): string {
  return citation.title?.trim() || citation.filename?.trim() || '참고 자료'
}

function getSourceMeta(citation: AiReportCitationResponse): string {
  const sourceMeta = [citation.publisher?.trim(), formatPublishedAt(citation.publishedAt)].filter(
    (value): value is string => Boolean(value),
  )
  return sourceMeta.length > 0 ? sourceMeta.join(' · ') : 'WhatIf 작성 자료'
}

function formatPublishedAt(value: string | null): string | null {
  if (value === null || value.length === 0) return null

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) return null
  return date.toLocaleDateString('ko-KR', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

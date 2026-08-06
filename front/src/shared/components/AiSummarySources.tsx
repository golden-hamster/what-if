import type { AiSummaryCitationResponse } from '../api/simulationApi'

export interface AiSummarySourcesProps {
  citations?: AiSummaryCitationResponse[]
}

interface ExternalCitation {
  citation: AiSummaryCitationResponse
  sourceUrl: string
}

export function AiSummarySources({ citations = [] }: AiSummarySourcesProps) {
  const externalCitations = getExternalCitations(citations)

  if (externalCitations.length === 0) {
    return null
  }

  return (
    <section className="ai-summary-sources" aria-labelledby="ai-summary-sources-title">
      <div className="ai-summary-sources-header">
        <h5 id="ai-summary-sources-title">참고 근거</h5>
        <span>{externalCitations.length}개</span>
      </div>
      <ul>
        {externalCitations.map(({ citation, sourceUrl }) => {
          const sourceTitle = getSourceTitle(citation)

          return (
            <li key={citation.fileId}>
              <div className="ai-summary-source-copy">
                <strong>{sourceTitle}</strong>
                <span>{getSourceMeta(citation)}</span>
              </div>
              <a
                aria-label={`${sourceTitle} 원문 보기 (새 탭)`}
                href={sourceUrl}
                rel="noopener noreferrer"
                target="_blank"
              >
                원문 보기
                <span aria-hidden="true">↗</span>
              </a>
            </li>
          )
        })}
      </ul>
    </section>
  )
}

function getExternalCitations(citations: AiSummaryCitationResponse[]): ExternalCitation[] {
  return citations.flatMap((citation) => {
    if (citation.documentType === 'internal') {
      return []
    }

    const sourceUrl = getSafeExternalUrl(citation.sourceUrl)
    return sourceUrl === null ? [] : [{ citation, sourceUrl }]
  })
}

function getSafeExternalUrl(value: string | null): string | null {
  if (value === null || value.length === 0) {
    return null
  }

  try {
    const url = new URL(value)
    return url.protocol === 'http:' || url.protocol === 'https:' ? url.toString() : null
  } catch {
    return null
  }
}

function getSourceTitle(citation: AiSummaryCitationResponse): string {
  return citation.title?.trim() || citation.filename?.trim() || '참고 자료'
}

function getSourceMeta(citation: AiSummaryCitationResponse): string {
  const sourceMeta = [citation.publisher?.trim(), formatPublishedAt(citation.publishedAt)].filter(
    (value): value is string => Boolean(value),
  )

  return sourceMeta.length > 0 ? sourceMeta.join(' · ') : '외부 자료'
}

function formatPublishedAt(value: string | null): string | null {
  if (value === null || value.length === 0) {
    return null
  }

  const date = new Date(value)
  if (Number.isNaN(date.getTime())) {
    return null
  }

  return date.toLocaleDateString('ko-KR', {
    day: 'numeric',
    month: 'short',
    year: 'numeric',
  })
}

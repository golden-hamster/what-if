import { useQuery } from '@tanstack/react-query'
import {
  aiSummaryQueryKey,
  getAiSummary,
  type AiSummaryResponse,
  type AiSummaryStatus,
} from '../api/simulationApi'
import { ApiError } from '../api/httpClient'
import { AiSummarySources } from './AiSummarySources'

const AI_SUMMARY_REFETCH_INTERVAL_MS = 3000

interface AiSummaryPanelProps {
  autoRefresh?: boolean
  simulationId: number
  variant?: 'compact' | 'full'
}

export function AiSummaryPanel({
  autoRefresh = true,
  simulationId,
  variant = 'full',
}: AiSummaryPanelProps) {
  const summaryQuery = useQuery<AiSummaryResponse, Error>({
    queryFn: () => getAiSummary(simulationId),
    queryKey: aiSummaryQueryKey(simulationId),
    refetchInterval: (query) => {
      if (!autoRefresh) {
        return false
      }

      const summary = query.state.data
      const error = query.state.error

      if (summary?.status === 'PENDING' || isNotFoundError(error)) {
        return AI_SUMMARY_REFETCH_INTERVAL_MS
      }

      return false
    },
    retry: false,
  })

  const summary = summaryQuery.data ?? null
  const isMissingSummary = isNotFoundError(summaryQuery.error)
  const queryErrorMessage =
    summaryQuery.isError && !isMissingSummary ? getErrorMessage(summaryQuery.error) : null
  const displayStatus = getDisplayStatus(summary, isMissingSummary)

  return (
    <section className={`ai-summary-panel ai-summary-panel--${variant}`} aria-live="polite">
      <div className="ai-summary-header">
        <div>
          <span className="label">AI Report</span>
          <h4>AI 리포트</h4>
        </div>
        {displayStatus !== null ? (
          <span className="ai-summary-status" data-status={getStatusTone(displayStatus)}>
            {getStatusLabel(displayStatus)}
          </span>
        ) : null}
      </div>

      {summaryQuery.isLoading ? (
        <p className="ai-summary-muted">AI 리포트 상태를 확인하는 중입니다.</p>
      ) : null}

      {!summaryQuery.isLoading && summary === null && isMissingSummary ? (
        <p className="ai-summary-muted">
          AI 리포트 요청을 확인하는 중입니다. 완료되면 자동으로 표시됩니다.
        </p>
      ) : null}

      {queryErrorMessage !== null ? (
        <p className="ai-summary-error" role="alert">
          {queryErrorMessage}
        </p>
      ) : null}

      {summary?.status === 'COMPLETED' && summary.summary !== null ? (
        variant === 'compact' ? (
          <p className="ai-summary-muted">AI 리포트가 준비되었습니다. 결과 화면에서 확인하세요.</p>
        ) : (
          <div className="ai-summary-content">
            <p>{summary.summary}</p>
            <span>{formatDateTime(summary.completedAt)}</span>
            <AiSummarySources citations={summary.citations} />
          </div>
        )
      ) : null}

      {summary?.status === 'FAILED' ? (
        <p className="ai-summary-error" role="alert">
          {summary.failureReason ?? 'AI 리포트 생성에 실패했습니다.'}
        </p>
      ) : null}

      {summary?.status === 'PENDING' ? (
        <p className="ai-summary-muted">
          AI 리포트를 생성하고 있습니다. 완료되면 자동으로 표시됩니다.
        </p>
      ) : null}
    </section>
  )
}

type AiSummaryDisplayStatus = AiSummaryStatus | 'WAITING'

function getDisplayStatus(
  summary: AiSummaryResponse | null,
  isMissingSummary: boolean,
): AiSummaryDisplayStatus | null {
  if (summary !== null) {
    return summary.status
  }

  return isMissingSummary ? 'WAITING' : null
}

function getStatusTone(status: AiSummaryDisplayStatus): AiSummaryStatus {
  if (status === 'WAITING') {
    return 'PENDING'
  }

  return status
}

function getStatusLabel(status: AiSummaryDisplayStatus): string {
  if (status === 'COMPLETED') {
    return '완료'
  }

  if (status === 'FAILED') {
    return '실패'
  }

  if (status === 'WAITING') {
    return '대기 중'
  }

  return '생성 중'
}

function isNotFoundError(error: Error | null): boolean {
  return error instanceof ApiError && error.status === 404
}

function getErrorMessage(error: Error): string {
  if (error instanceof ApiError) {
    return error.message
  }

  return error.message
}

function formatDateTime(value: string | null): string {
  if (value === null || value.length === 0) {
    return '-'
  }

  const date = new Date(value)

  if (Number.isNaN(date.getTime())) {
    return value
  }

  return date.toLocaleString('ko-KR', {
    dateStyle: 'medium',
    timeStyle: 'short',
  })
}
